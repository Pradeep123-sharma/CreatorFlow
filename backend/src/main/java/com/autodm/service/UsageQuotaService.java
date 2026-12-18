package com.autodm.service;

import com.autodm.entity.DeliveryQuotaReservation;
import com.autodm.entity.MonthlyUserDmUsage;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.QuotaReservationOutcome;
import com.autodm.enums.QuotaReservationStatus;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.DeliveryQuotaReservationRepository;
import com.autodm.repository.MonthlyIgAccountDmUsageRepository;
import com.autodm.repository.MonthlyUserDmUsageRepository;
import com.autodm.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;

@Service
public class UsageQuotaService {

    private static final ZoneId ACCOUNTING_ZONE = ZoneId.of("Asia/Kolkata");

    private final EntitlementService entitlementService;
    private final MonthlyUserDmUsageRepository usageRepository;
    private final DeliveryQuotaReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final MonthlyIgAccountDmUsageRepository igUsageRepository;
    private final SubscriptionService subscriptionService;
    private final Clock clock;

    public UsageQuotaService(
            EntitlementService entitlementService,
            MonthlyUserDmUsageRepository usageRepository,
            DeliveryQuotaReservationRepository reservationRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this(entitlementService, usageRepository, reservationRepository, userRepository, null, null, clock);
    }

    @Autowired
    public UsageQuotaService(
            EntitlementService entitlementService,
            MonthlyUserDmUsageRepository usageRepository,
            DeliveryQuotaReservationRepository reservationRepository,
            UserRepository userRepository,
            MonthlyIgAccountDmUsageRepository igUsageRepository,
            SubscriptionService subscriptionService,
            Clock clock
    ) {
        this.entitlementService = entitlementService;
        this.usageRepository = usageRepository;
        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
        this.igUsageRepository = igUsageRepository;
        this.subscriptionService = subscriptionService;
        this.clock = clock;
    }

    @Transactional
    public QuotaReservationOutcome reserve(
            Long userId,
            Long webhookEventId,
            Long deliveryId,
            String limitEntitlementKey
    ) {
        return reserve(userId, webhookEventId, deliveryId, limitEntitlementKey, null);
    }

    @Transactional
    public QuotaReservationOutcome reserve(
            Long userId,
            Long webhookEventId,
            Long deliveryId,
            String limitEntitlementKey,
            String igUserId
    ) {
        validatePositiveId(userId, "User ID");
        validatePositiveId(webhookEventId, "Webhook event ID");
        validatePositiveId(deliveryId, "Delivery ID");
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new IllegalArgumentException("User does not exist"));

        Optional<DeliveryQuotaReservation> existing =
                reservationRepository.findByWebhookEventIdForUpdate(webhookEventId);
        if (existing.isPresent()) {
            return existingReservationOutcome(existing.get(), userId, deliveryId);
        }

        EntitlementResult<Long> entitlement =
                entitlementService.getNumericLimit(userId, limitEntitlementKey);
        if (entitlement.status() == EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION) {
            return QuotaReservationOutcome.NO_ACTIVE_SUBSCRIPTION;
        }
        if (entitlement.status() == EntitlementResult.Status.MISSING_ENTITLEMENT) {
            return QuotaReservationOutcome.MISSING_LIMIT;
        }
        if (entitlement.status() != EntitlementResult.Status.AVAILABLE) {
            return QuotaReservationOutcome.INVALID_LIMIT;
        }

        Long limit = entitlement.value().orElse(null);
        if (limit == null || limit < 0) {
            return QuotaReservationOutcome.INVALID_LIMIT;
        }

        String usageMonth = currentUsageMonth();
        usageRepository.ensureCounter(userId, usageMonth);
        reservationRepository.insertPendingIfAbsent(
                webhookEventId,
                deliveryId,
                userId,
                usageMonth
        );

        Optional<DeliveryQuotaReservation> reservation =
                reservationRepository.findByWebhookEventIdForUpdate(webhookEventId);
        if (reservation.isEmpty()) {
            if (reservationRepository.findByLatestDeliveryIdForUpdate(deliveryId).isPresent()) {
                return QuotaReservationOutcome.CONFLICT;
            }
            throw new IllegalStateException("Quota reservation insert did not create a reservation");
        }

        DeliveryQuotaReservation row = reservation.get();
        if (!Objects.equals(row.getUserId(), userId)) {
            return QuotaReservationOutcome.CONFLICT;
        }
        if (row.getStatus() != QuotaReservationStatus.PENDING) {
            return existingReservationOutcome(row, userId, deliveryId);
        }

        int reserved = usageRepository.reserveOne(userId, usageMonth, limit);
        if (reserved == 0) {
            reservationRepository.deletePendingByWebhookEventId(webhookEventId);
            return QuotaReservationOutcome.QUOTA_EXHAUSTED;
        }
        if (reserved != 1) {
            throw new IllegalStateException("Quota reservation counter update affected multiple rows");
        }

        if (shouldEnforceIgAccountCap(userId, igUserId)) {
            String normalizedIgUserId = igUserId.strip();
            igUsageRepository.ensureCounter(normalizedIgUserId, usageMonth);
            int igReserved = igUsageRepository.reserveOne(normalizedIgUserId, usageMonth, limit);
            if (igReserved == 0) {
                int released = usageRepository.releaseOne(userId, usageMonth);
                verifyCounterUpdated(released);
                reservationRepository.deletePendingByWebhookEventId(webhookEventId);
                return QuotaReservationOutcome.QUOTA_EXHAUSTED;
            }
            if (igReserved != 1) {
                throw new IllegalStateException("Instagram quota reservation counter update affected multiple rows");
            }
            row.setIgUserId(normalizedIgUserId);
            row.setIgReserved(true);
        }

        row.setStatus(QuotaReservationStatus.RESERVED);
        reservationRepository.saveAndFlush(row);
        return QuotaReservationOutcome.RESERVED;
    }

    @Transactional
    public QuotaReservationOutcome commitForDelivery(Long deliveryId) {
        validatePositiveId(deliveryId, "Delivery ID");
        return commit(reservationRepository.findByLatestDeliveryIdForUpdate(deliveryId));
    }

    @Transactional
    public QuotaReservationOutcome commitForWebhookEvent(Long webhookEventId) {
        validatePositiveId(webhookEventId, "Webhook event ID");
        return commit(reservationRepository.findByWebhookEventIdForUpdate(webhookEventId));
    }

    @Transactional
    public QuotaReservationOutcome releaseForDelivery(Long deliveryId) {
        validatePositiveId(deliveryId, "Delivery ID");
        return release(reservationRepository.findByLatestDeliveryIdForUpdate(deliveryId));
    }

    @Transactional
    public QuotaReservationOutcome releaseForWebhookEvent(Long webhookEventId) {
        validatePositiveId(webhookEventId, "Webhook event ID");
        return release(reservationRepository.findByWebhookEventIdForUpdate(webhookEventId));
    }

    @Transactional
    public QuotaReservationOutcome releaseReservedForWebhookEvent(Long webhookEventId) {
        validatePositiveId(webhookEventId, "Webhook event ID");
        Optional<DeliveryQuotaReservation> candidate =
                reservationRepository.findByWebhookEventIdForUpdate(webhookEventId);
        if (candidate.isPresent() && candidate.get().getStatus() == QuotaReservationStatus.UNKNOWN) {
            return QuotaReservationOutcome.UNKNOWN;
        }
        return release(candidate);
    }

    @Transactional
    public QuotaReservationOutcome markUnknownForDelivery(Long deliveryId) {
        validatePositiveId(deliveryId, "Delivery ID");
        return markUnknown(reservationRepository.findByLatestDeliveryIdForUpdate(deliveryId));
    }

    @Transactional
    public QuotaReservationOutcome markUnknownForWebhookEvent(Long webhookEventId) {
        validatePositiveId(webhookEventId, "Webhook event ID");
        return markUnknown(reservationRepository.findByWebhookEventIdForUpdate(webhookEventId));
    }

    @Transactional(readOnly = true)
    public EntitlementResult<QuotaSnapshot> getUsage(Long userId, String limitEntitlementKey) {
        validatePositiveId(userId, "User ID");

        EntitlementResult<Long> entitlement =
                entitlementService.getNumericLimit(userId, limitEntitlementKey);
        if (entitlement.status() != EntitlementResult.Status.AVAILABLE) {
            return EntitlementResult.unavailable(entitlement.status());
        }

        long limit = entitlement.value().orElseThrow();
        if (limit < 0) {
            return EntitlementResult.unavailable(EntitlementResult.Status.TYPE_MISMATCH);
        }

        String usageMonth = currentUsageMonth();
        Optional<MonthlyUserDmUsage> usage =
                usageRepository.findByUserIdAndUsageMonth(userId, usageMonth);
        long used = usage.map(MonthlyUserDmUsage::getUsedCount).orElse(0L);
        long reserved = usage.map(MonthlyUserDmUsage::getReservedCount).orElse(0L);
        long remaining = remaining(limit, used, reserved);

        return EntitlementResult.available(
                new QuotaSnapshot(usageMonth, limit, used, reserved, remaining)
        );
    }

    private QuotaReservationOutcome existingReservationOutcome(
            DeliveryQuotaReservation reservation,
            Long userId,
            Long deliveryId
    ) {
        if (!Objects.equals(reservation.getUserId(), userId)) {
            return QuotaReservationOutcome.CONFLICT;
        }

        return switch (reservation.getStatus()) {
            case PENDING -> QuotaReservationOutcome.IN_PROGRESS;
            case RESERVED -> {
                updateDeliveryLink(reservation, deliveryId);
                yield QuotaReservationOutcome.ALREADY_RESERVED;
            }
            case UNKNOWN -> {
                updateDeliveryLink(reservation, deliveryId);
                yield QuotaReservationOutcome.UNKNOWN;
            }
            case COMMITTED -> QuotaReservationOutcome.ALREADY_COMMITTED;
            case RELEASED -> QuotaReservationOutcome.ALREADY_RELEASED;
        };
    }

    private void updateDeliveryLink(DeliveryQuotaReservation reservation, Long deliveryId) {
        if (!Objects.equals(reservation.getLatestDeliveryId(), deliveryId)) {
            reservation.setLatestDeliveryId(deliveryId);
            reservationRepository.saveAndFlush(reservation);
        }
    }

    private QuotaReservationOutcome commit(Optional<DeliveryQuotaReservation> candidate) {
        if (candidate.isEmpty()) {
            return QuotaReservationOutcome.RESERVATION_NOT_FOUND;
        }

        DeliveryQuotaReservation reservation = candidate.get();
        if (reservation.getStatus() == QuotaReservationStatus.COMMITTED) {
            return QuotaReservationOutcome.ALREADY_COMMITTED;
        }
        if (reservation.getStatus() == QuotaReservationStatus.RELEASED) {
            return QuotaReservationOutcome.ALREADY_RELEASED;
        }
        if (reservation.getStatus() == QuotaReservationStatus.PENDING) {
            return QuotaReservationOutcome.IN_PROGRESS;
        }

        int updated = usageRepository.commitOne(reservation.getUserId(), reservation.getUsageMonth());
        verifyCounterUpdated(updated);
        if (reservation.isIgReserved() && igUsageRepository != null && reservation.getIgUserId() != null) {
            int igUpdated = igUsageRepository.commitOne(reservation.getIgUserId(), reservation.getUsageMonth());
            verifyCounterUpdated(igUpdated);
        }
        reservation.setStatus(QuotaReservationStatus.COMMITTED);
        reservationRepository.saveAndFlush(reservation);
        return QuotaReservationOutcome.COMMITTED;
    }

    private QuotaReservationOutcome release(Optional<DeliveryQuotaReservation> candidate) {
        if (candidate.isEmpty()) {
            return QuotaReservationOutcome.RESERVATION_NOT_FOUND;
        }

        DeliveryQuotaReservation reservation = candidate.get();
        if (reservation.getStatus() == QuotaReservationStatus.RELEASED) {
            return QuotaReservationOutcome.ALREADY_RELEASED;
        }
        if (reservation.getStatus() == QuotaReservationStatus.COMMITTED) {
            return QuotaReservationOutcome.ALREADY_COMMITTED;
        }
        if (reservation.getStatus() == QuotaReservationStatus.PENDING) {
            return QuotaReservationOutcome.IN_PROGRESS;
        }

        int updated = usageRepository.releaseOne(reservation.getUserId(), reservation.getUsageMonth());
        verifyCounterUpdated(updated);
        if (reservation.isIgReserved() && igUsageRepository != null && reservation.getIgUserId() != null) {
            int igUpdated = igUsageRepository.releaseOne(reservation.getIgUserId(), reservation.getUsageMonth());
            verifyCounterUpdated(igUpdated);
        }
        reservation.setStatus(QuotaReservationStatus.RELEASED);
        reservationRepository.saveAndFlush(reservation);
        return QuotaReservationOutcome.RELEASED;
    }

    private boolean shouldEnforceIgAccountCap(Long userId, String igUserId) {
        if (igUsageRepository == null || subscriptionService == null
                || igUserId == null || igUserId.isBlank()) {
            return false;
        }
        Optional<UserSubscription> current = subscriptionService.getCurrentActiveSubscription(userId);
        if (current.isEmpty()) {
            return false;
        }
        UserSubscription subscription = current.get();
        return subscription.getPriceMinor() == 0L
                || subscription.getStatus() == SubscriptionStatus.TRIALING;
    }

    private QuotaReservationOutcome markUnknown(Optional<DeliveryQuotaReservation> candidate) {
        if (candidate.isEmpty()) {
            return QuotaReservationOutcome.RESERVATION_NOT_FOUND;
        }

        DeliveryQuotaReservation reservation = candidate.get();
        if (reservation.getStatus() == QuotaReservationStatus.UNKNOWN) {
            return QuotaReservationOutcome.UNKNOWN;
        }
        if (reservation.getStatus() == QuotaReservationStatus.COMMITTED) {
            return QuotaReservationOutcome.ALREADY_COMMITTED;
        }
        if (reservation.getStatus() == QuotaReservationStatus.RELEASED) {
            return QuotaReservationOutcome.ALREADY_RELEASED;
        }
        if (reservation.getStatus() == QuotaReservationStatus.PENDING) {
            return QuotaReservationOutcome.IN_PROGRESS;
        }

        reservation.setStatus(QuotaReservationStatus.UNKNOWN);
        reservationRepository.saveAndFlush(reservation);
        return QuotaReservationOutcome.UNKNOWN;
    }

    private String currentUsageMonth() {
        return YearMonth.now(clock.withZone(ACCOUNTING_ZONE)).toString();
    }

    private long remaining(long limit, long used, long reserved) {
        long afterUsed = limit > used ? limit - used : 0;
        return afterUsed > reserved ? afterUsed - reserved : 0;
    }

    private void verifyCounterUpdated(int updated) {
        if (updated != 1) {
            throw new IllegalStateException("Quota counters and reservation status are inconsistent");
        }
    }

    private void validatePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(label + " must be positive");
        }
    }
}
