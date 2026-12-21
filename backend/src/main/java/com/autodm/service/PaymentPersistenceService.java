package com.autodm.service;

import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.PaymentGatewayInitiation;
import com.autodm.dto.PaymentGatewayRequest;
import com.autodm.dto.PaymentResponse;
import com.autodm.entity.PaymentEntitlementSnapshot;
import com.autodm.entity.PaymentEvent;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PaymentEventProcessingStatus;
import com.autodm.enums.PaymentEventVerificationStatus;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.gateway.PaymentGateway;
import com.autodm.gateway.UnsupportedPaymentRequestException;
import com.autodm.repository.PaymentEntitlementSnapshotRepository;
import com.autodm.repository.PaymentEventRepository;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class PaymentPersistenceService {

    private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");
    private static final List<PaymentStatus> OPEN_OR_PAID_STATUSES =
            List.of(PaymentStatus.CREATED, PaymentStatus.PENDING, PaymentStatus.SUCCEEDED);

    private final UserRepository userRepository;
    private final UserSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final PlanEntitlementRepository planEntitlementRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final PaymentEntitlementSnapshotRepository entitlementSnapshotRepository;
    private final PaymentEventRepository paymentEventRepository;
    private final Clock clock;

    public PaymentPersistenceService(
            UserRepository userRepository,
            UserSubscriptionRepository subscriptionRepository,
            SubscriptionPlanRepository planRepository,
            PlanEntitlementRepository planEntitlementRepository,
            PaymentTransactionRepository paymentRepository,
            PaymentEntitlementSnapshotRepository entitlementSnapshotRepository,
            PaymentEventRepository paymentEventRepository,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.planEntitlementRepository = planEntitlementRepository;
        this.paymentRepository = paymentRepository;
        this.entitlementSnapshotRepository = entitlementSnapshotRepository;
        this.paymentEventRepository = paymentEventRepository;
        this.clock = clock;
    }

    @Transactional
    public CheckoutRecord createCheckout(
            String userEmail,
            CheckoutRequest request,
            PaymentGateway gateway
    ) {
        PaymentProvider provider = gateway.provider();
        User user = userRepository.findByEmailForUpdate(userEmail).orElse(null);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user was not found");
        }

        var existing = paymentRepository.findByUser_IdAndIdempotencyKey(
                user.getId(),
                request.idempotencyKey()
        );
        if (existing.isPresent()) {
            PaymentTransaction payment = existing.get();
            if (!payment.getPlan().getId().equals(request.planId())
                    || payment.getProvider() != provider
                    || !Objects.equals(payment.getPayuEnvironment(), gateway.payuEnvironment())) {
                throw conflict("Idempotency key was already used for a different checkout");
            }
            if (payment.getAmountMinor() > 0L
                    && (payment.getStatus() == PaymentStatus.CREATED || payment.getStatus() == PaymentStatus.PENDING)) {
                validateGatewayCheckout(gateway, payment, request, userEmail);
            }
            return new CheckoutRecord(payment, false);
        }

        List<UserSubscription> activeSubscriptions = subscriptionRepository.findCurrentByUserId(
                user.getId(),
                SubscriptionStatus.ACTIVE,
                clock.instant()
        );
        if (activeSubscriptions.stream().anyMatch(sub -> sub.getPlan().getId().equals(request.planId()))) {
            throw conflict("You already have an active subscription for this plan");
        }
        Optional<PaymentTransaction> awaitingActivation = paymentRepository
                .findFirstByUser_IdAndStatusAndActivatedSubscriptionIsNullOrderByCreatedAtDesc(
                        user.getId(),
                        PaymentStatus.SUCCEEDED
                );
        if (awaitingActivation.isPresent()) {
            throw conflict("A verified payment is already awaiting subscription activation");
        }
        Optional<PaymentTransaction> openCheckout = paymentRepository.findFirstByUser_IdAndStatusInOrderByCreatedAtDesc(
                user.getId(),
                OPEN_OR_PAID_STATUSES.subList(0, 2)
        );
        if (openCheckout.isPresent()) {
            PaymentTransaction open = openCheckout.get();
            if (open.getPlan().getId().equals(request.planId())
                    && open.getProvider() == provider
                    && Objects.equals(open.getPayuEnvironment(), gateway.payuEnvironment())) {
                if (open.getAmountMinor() > 0L) {
                    validateGatewayCheckout(gateway, open, request, userEmail);
                }
                return new CheckoutRecord(open, false);
            }
            throw conflict("An existing checkout must be completed or cancelled before starting another");
        }

        SubscriptionPlan plan = planRepository.findByIdAndPublishedTrue(request.planId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Published plan not found"));
        if (plan.isEnterprise()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enterprise plans require contacting sales and cannot be purchased directly"
            );
        }
        if (!plan.isActive()) {
            throw conflict("Selected plan is currently inactive");
        }
        validateSupportedPlanTransition(activeSubscriptions, plan);
        List<PlanEntitlement> planEntitlements =
                planEntitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(plan.getId());
        validatePlan(plan, planEntitlements);
        if (plan.getPriceMinor() > 0L) {
            try {
                gateway.validateCheckout(new PaymentGatewayRequest(
                        "checkout-validation",
                        plan.getPriceMinor(),
                        plan.getCurrency(),
                        PaymentStatus.CREATED,
                        plan.getName(),
                        request.firstName(),
                        userEmail,
                        request.phone()
                ));
            } catch (UnsupportedPaymentRequestException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
            }
        }

        PaymentTransaction payment = PaymentTransaction.builder()
                .merchantTransactionId(generateMerchantTransactionId())
                .idempotencyKey(request.idempotencyKey())
                .user(user)
                .plan(plan)
                .planNameSnapshot(plan.getName())
                .provider(provider)
                .payuEnvironment(gateway.payuEnvironment())
                .amountMinor(plan.getPriceMinor())
                .currency(plan.getCurrency())
                .priceMinorSnapshot(plan.getPriceMinor())
                .currencySnapshot(plan.getCurrency())
                .billingIntervalSnapshot(plan.getBillingInterval())
                .billingIntervalCountSnapshot(plan.getBillingIntervalCount())
                .billingEmailSnapshot(user.getEmail())
                .status(PaymentStatus.CREATED)
                .build();
        PaymentTransaction saved = paymentRepository.saveAndFlush(payment);

        List<PaymentEntitlementSnapshot> snapshots = planEntitlements.stream()
                .map(entitlement -> PaymentEntitlementSnapshot.builder()
                        .paymentTransaction(saved)
                        .entitlementKey(entitlement.getEntitlementKey())
                        .entitlementType(entitlement.getEntitlementType())
                        .booleanValue(entitlement.getBooleanValue())
                        .numericValue(entitlement.getNumericValue())
                        .build())
                .toList();
        entitlementSnapshotRepository.saveAllAndFlush(snapshots);
        return new CheckoutRecord(saved, true);
    }

    @Transactional
    public PaymentTransaction markFreeCheckoutSucceeded(Long paymentId) {
        PaymentTransaction payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getAmountMinor() != 0L) {
            throw conflict("Only free plans can succeed without payment gateway confirmation");
        }
        if (payment.getStatus() == PaymentStatus.CREATED || payment.getStatus() == PaymentStatus.PENDING) {
            Instant now = clock.instant();
            payment.setStatus(PaymentStatus.SUCCEEDED);
            payment.setCompletedAt(now);
            assignReceiptNumberIfSucceeded(payment, now);
            payment = paymentRepository.saveAndFlush(payment);
        } else if (payment.getStatus() == PaymentStatus.SUCCEEDED && payment.getReceiptNumber() == null) {
            assignReceiptNumberIfSucceeded(payment, payment.getCompletedAt());
            payment = paymentRepository.saveAndFlush(payment);
        }
        return payment;
    }

    private void validateGatewayCheckout(
            PaymentGateway gateway,
            PaymentTransaction payment,
            CheckoutRequest request,
            String userEmail
    ) {
        try {
            gateway.validateCheckout(new PaymentGatewayRequest(
                    payment.getMerchantTransactionId(),
                    payment.getAmountMinor(),
                    payment.getCurrency(),
                    payment.getStatus(),
                    payment.getPlanNameSnapshot(),
                    request.firstName(),
                    userEmail,
                    request.phone()
            ));
        } catch (UnsupportedPaymentRequestException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
    }

    @Transactional
    public PaymentTransaction markInitiated(Long paymentId, String providerReference) {
        if (providerReference == null || providerReference.isBlank() || providerReference.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Payment provider returned an invalid reference");
        }

        PaymentTransaction payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getStatus() == PaymentStatus.PENDING
                && providerReference.equals(payment.getProviderTransactionReference())) {
            return payment;
        }
        if (payment.getStatus() != PaymentStatus.CREATED) {
            throw conflict("Payment cannot be initiated from its current state");
        }

        payment.setProviderTransactionReference(providerReference);
        payment.setStatus(PaymentStatus.PENDING);
        return paymentRepository.saveAndFlush(payment);
    }

    @Transactional(readOnly = true)
    public Optional<PaymentTransaction> findLatestOpenPayment(String userEmail) {
        return paymentRepository.findFirstByUser_EmailAndStatusInOrderByCreatedAtDesc(
                userEmail,
                OPEN_OR_PAID_STATUSES.subList(0, 2)
        );
    }

    @Transactional
    public PaymentTransaction markInitiationFailed(Long paymentId, String eventType) {
        PaymentTransaction payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getStatus() != PaymentStatus.CREATED) {
            return payment;
        }
        Instant now = clock.instant();
        String providerEventId = eventType + "-" + payment.getMerchantTransactionId();
        if (paymentEventRepository.findByProviderAndProviderEventId(payment.getProvider(), providerEventId).isEmpty()) {
            paymentEventRepository.saveAndFlush(PaymentEvent.builder()
                    .paymentTransaction(payment)
                    .provider(payment.getProvider())
                    .providerEventId(providerEventId)
                    .eventType(eventType)
                    .processingStatus(PaymentEventProcessingStatus.PROCESSED)
                    .verificationStatus(PaymentEventVerificationStatus.VERIFIED)
                    .verifiedAt(now)
                    .processedAt(now)
                    .build());
        }
        payment.setStatus(PaymentStatus.FAILED);
        payment.setCompletedAt(now);
        return paymentRepository.saveAndFlush(payment);
    }

    @Transactional
    public PaymentTransaction cancelPendingPayment(
            String userEmail,
            String merchantTransactionId,
            String eventType
    ) {
        PaymentTransaction payment = paymentRepository.findByUserEmailAndMerchantTransactionIdForUpdate(
                        userEmail,
                        merchantTransactionId
                )
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            throw conflict("Completed payments cannot be cancelled");
        }
        if (payment.getStatus() == PaymentStatus.CANCELLED || payment.getStatus() == PaymentStatus.FAILED) {
            return payment;
        }
        Instant now = clock.instant();
        String providerEventId = eventType + "-" + payment.getMerchantTransactionId();
        if (paymentEventRepository.findByProviderAndProviderEventId(payment.getProvider(), providerEventId).isEmpty()) {
            paymentEventRepository.saveAndFlush(PaymentEvent.builder()
                    .paymentTransaction(payment)
                    .provider(payment.getProvider())
                    .providerEventId(providerEventId)
                    .eventType(eventType)
                    .processingStatus(PaymentEventProcessingStatus.PROCESSED)
                    .verificationStatus(PaymentEventVerificationStatus.VERIFIED)
                    .verifiedAt(now)
                    .processedAt(now)
                    .build());
        }
        payment.setStatus(PaymentStatus.CANCELLED);
        payment.setCompletedAt(now);
        return paymentRepository.saveAndFlush(payment);
    }

    @Transactional(readOnly = true)
    public PaymentTransaction findPayment(String userEmail, String merchantTransactionId) {
        return paymentRepository.findByUser_EmailAndMerchantTransactionId(userEmail, merchantTransactionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    @Transactional(readOnly = true)
    public PaymentTransaction findPaymentByMerchantTransactionId(String merchantTransactionId) {
        return paymentRepository.findByMerchantTransactionId(merchantTransactionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    @Transactional(readOnly = true)
    public Page<PaymentTransaction> findPaymentHistory(String userEmail, Pageable pageable) {
        return paymentRepository.findByUser_EmailOrderByCreatedAtDesc(userEmail, pageable);
    }

    @Transactional
    public void recordRejectedPayuEvent(
            String merchantTransactionId,
            String providerEventId,
            String eventType
    ) {
        var optionalPayment = paymentRepository.findByMerchantTransactionIdForUpdate(merchantTransactionId);
        if (optionalPayment.isEmpty()) {
            return;
        }
        if (paymentEventRepository.findByProviderAndProviderEventId(PaymentProvider.PAYU, providerEventId).isPresent()) {
            return;
        }
        Instant now = clock.instant();
        PaymentEvent event = PaymentEvent.builder()
                .paymentTransaction(optionalPayment.get())
                .provider(PaymentProvider.PAYU)
                .providerEventId(providerEventId)
                .eventType(eventType)
                .processingStatus(PaymentEventProcessingStatus.FAILED)
                .verificationStatus(PaymentEventVerificationStatus.REJECTED)
                .verifiedAt(now)
                .processedAt(now)
                .build();
        paymentEventRepository.saveAndFlush(event);
    }

    @Transactional
    public PaymentTransaction applyVerifiedPayuResult(
            String merchantTransactionId,
            String providerEventId,
            String eventType,
            String providerTransactionReference,
            PaymentStatus verifiedStatus
    ) {
        PaymentTransaction payment = paymentRepository.findByMerchantTransactionIdForUpdate(merchantTransactionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getProvider() != PaymentProvider.PAYU) {
            throw conflict("Only PayU payments can be processed by PayU callbacks");
        }

        var existingEvent = paymentEventRepository.findByProviderAndProviderEventId(
                PaymentProvider.PAYU,
                providerEventId
        );
        if (existingEvent.isPresent()
                && existingEvent.get().getProcessingStatus() == PaymentEventProcessingStatus.PROCESSED) {
            return payment;
        }

        Instant now = clock.instant();
        if (existingEvent.isEmpty()) {
            PaymentEvent event = PaymentEvent.builder()
                    .paymentTransaction(payment)
                    .provider(PaymentProvider.PAYU)
                    .providerEventId(providerEventId)
                    .eventType(eventType)
                    .processingStatus(PaymentEventProcessingStatus.PROCESSED)
                    .verificationStatus(PaymentEventVerificationStatus.VERIFIED)
                    .verifiedAt(now)
                    .processedAt(now)
                    .build();
            paymentEventRepository.saveAndFlush(event);
        } else {
            PaymentEvent event = existingEvent.get();
            event.setVerificationStatus(PaymentEventVerificationStatus.VERIFIED);
            event.setProcessingStatus(PaymentEventProcessingStatus.PROCESSED);
            event.setVerifiedAt(now);
            event.setProcessedAt(now);
            paymentEventRepository.saveAndFlush(event);
        }

        // Preserve verified successful transactions against out-of-order events,
        // but allow a delayed verified SUCCEEDED result to recover a locally cancelled or timed-out payment.
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            if (payment.getReceiptNumber() == null) {
                assignReceiptNumberIfSucceeded(payment, payment.getCompletedAt());
                return paymentRepository.saveAndFlush(payment);
            }
            return payment;
        }
        if ((payment.getStatus() == PaymentStatus.FAILED || payment.getStatus() == PaymentStatus.CANCELLED)
                && verifiedStatus != PaymentStatus.SUCCEEDED) {
            return payment;
        }

        if (providerTransactionReference != null
                && !providerTransactionReference.isBlank()
                && providerTransactionReference.length() <= 255
                && (payment.getProviderTransactionReference() == null
                || payment.getProviderTransactionReference().equals(payment.getMerchantTransactionId()))) {
            payment.setProviderTransactionReference(providerTransactionReference.trim());
        }

        if (verifiedStatus == PaymentStatus.SUCCEEDED
                || verifiedStatus == PaymentStatus.FAILED
                || verifiedStatus == PaymentStatus.CANCELLED) {
            payment.setStatus(verifiedStatus);
            payment.setCompletedAt(now);
            if (verifiedStatus == PaymentStatus.SUCCEEDED) {
                assignReceiptNumberIfSucceeded(payment, now);
            }
        } else if (verifiedStatus == PaymentStatus.PENDING && payment.getStatus() == PaymentStatus.CREATED) {
            payment.setStatus(PaymentStatus.PENDING);
        }
        return paymentRepository.saveAndFlush(payment);
    }

    @Transactional
    public PaymentTransaction applyMockResult(
            String userEmail,
            String merchantTransactionId,
            PaymentStatus targetStatus
    ) {
        if (!EnumSet.of(PaymentStatus.SUCCEEDED, PaymentStatus.FAILED, PaymentStatus.CANCELLED)
                .contains(targetStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported mock result");
        }

        PaymentTransaction payment = paymentRepository
                .findByUserEmailAndMerchantTransactionIdForUpdate(userEmail, merchantTransactionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (payment.getProvider() != PaymentProvider.MOCK) {
            throw conflict("Only mock payments can be simulated");
        }

        String providerEventId = mockEventId(merchantTransactionId, targetStatus);
        var existingEvent = paymentEventRepository.findByProviderAndProviderEventId(
                PaymentProvider.MOCK,
                providerEventId
        );
        if (payment.getStatus() == targetStatus && existingEvent.isPresent()) {
            return payment;
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw conflict("Payment has already reached a different terminal state");
        }

        Instant now = clock.instant();
        PaymentEvent event = PaymentEvent.builder()
                .paymentTransaction(payment)
                .provider(PaymentProvider.MOCK)
                .providerEventId(providerEventId)
                .eventType("payment." + targetStatus.name().toLowerCase())
                .processingStatus(PaymentEventProcessingStatus.PROCESSED)
                .verificationStatus(PaymentEventVerificationStatus.VERIFIED)
                .verifiedAt(now)
                .processedAt(now)
                .build();
        paymentEventRepository.saveAndFlush(event);
        payment.setStatus(targetStatus);
        payment.setCompletedAt(now);
        if (targetStatus == PaymentStatus.SUCCEEDED) {
            assignReceiptNumberIfSucceeded(payment, now);
        }
        return paymentRepository.saveAndFlush(payment);
    }

    @Transactional
    public void recordActivationConflict(Long paymentId, String eventType) {
        if (paymentId == null) {
            return;
        }
        var optionalPayment = paymentRepository.findByIdForUpdate(paymentId);
        if (optionalPayment.isEmpty()) {
            return;
        }
        PaymentTransaction payment = optionalPayment.get();
        String providerEventId = "activation-conflict-" + payment.getMerchantTransactionId();
        if (paymentEventRepository.findByProviderAndProviderEventId(payment.getProvider(), providerEventId).isPresent()) {
            return;
        }
        String safeEventType = (eventType == null || eventType.isBlank())
                ? "subscription.activation.conflict"
                : eventType.trim();
        if (safeEventType.length() > 100) {
            safeEventType = safeEventType.substring(0, 100);
        }
        Instant now = clock.instant();
        paymentEventRepository.saveAndFlush(PaymentEvent.builder()
                .paymentTransaction(payment)
                .provider(payment.getProvider())
                .providerEventId(providerEventId)
                .eventType(safeEventType)
                .processingStatus(PaymentEventProcessingStatus.FAILED)
                .verificationStatus(PaymentEventVerificationStatus.VERIFIED)
                .verifiedAt(now)
                .processedAt(now)
                .build());
    }

    public PaymentResponse toResponse(PaymentTransaction payment) {
        return toResponse(
                payment,
                payment.getStatus() == PaymentStatus.CREATED || payment.getStatus() == PaymentStatus.PENDING
        );
    }

    public PaymentResponse toResponse(PaymentTransaction payment, boolean cancellable) {
        boolean isSucceeded = payment.getStatus() == PaymentStatus.SUCCEEDED;
        UserSubscription subscription = payment.getActivatedSubscription();
        return new PaymentResponse(
                payment.getId(),
                payment.getMerchantTransactionId(),
                payment.getProvider(),
                payment.getStatus(),
                payment.getAmountMinor(),
                payment.getCurrency(),
                payment.getPlanNameSnapshot(),
                payment.getPriceMinorSnapshot(),
                payment.getCurrencySnapshot(),
                payment.getBillingIntervalSnapshot(),
                payment.getBillingIntervalCountSnapshot(),
                payment.getCreatedAt(),
                payment.getCompletedAt(),
                null,
                Map.of(),
                subscription != null ? subscription.getId() : null,
                cancellable,
                isSucceeded ? payment.getReceiptNumber() : null,
                payment.getBillingEmailSnapshot(),
                isSucceeded && subscription != null ? subscription.getStartsAt() : null,
                isSucceeded && subscription != null ? subscription.getExpiresAt() : null
        );
    }

    private void assignReceiptNumberIfSucceeded(PaymentTransaction payment, Instant completedAt) {
        if (payment.getStatus() != PaymentStatus.SUCCEEDED
                || payment.getReceiptNumber() != null
                || payment.getId() == null) {
            return;
        }
        Instant timestamp = completedAt != null
                ? completedAt
                : (payment.getCompletedAt() != null ? payment.getCompletedAt() : clock.instant());
        String datePart = DateTimeFormatter.BASIC_ISO_DATE.withZone(ZoneOffset.UTC).format(timestamp);
        payment.setReceiptNumber("INF-REC-" + datePart + "-" + String.format("%06d", payment.getId()));
    }

    public PaymentResponse toResponse(
            PaymentTransaction payment,
            PaymentGatewayInitiation initiation
    ) {
        PaymentResponse response = toResponse(payment);
        if (initiation == null) {
            return response;
        }
        return new PaymentResponse(
                response.id(),
                response.merchantTransactionId(),
                response.provider(),
                response.status(),
                response.amountMinor(),
                response.currency(),
                response.planName(),
                response.priceMinorSnapshot(),
                response.currencySnapshot(),
                response.billingIntervalSnapshot(),
                response.billingIntervalCountSnapshot(),
                response.createdAt(),
                response.completedAt(),
                initiation.checkoutUrl(),
                initiation.checkoutFields(),
                response.activatedSubscriptionId(),
                response.cancellable(),
                response.receiptNumber(),
                response.billedToEmail(),
                response.billingPeriodStart(),
                response.billingPeriodEnd()
        );
    }

    private void validatePlan(SubscriptionPlan plan, List<PlanEntitlement> entitlements) {
        boolean validCurrency;
        try {
            validCurrency = plan.getCurrency() != null
                    && CURRENCY_CODE.matcher(plan.getCurrency()).matches()
                    && Currency.getInstance(plan.getCurrency()) != null;
        } catch (IllegalArgumentException ex) {
            validCurrency = false;
        }
        if (!plan.isPublished()
                || plan.getPriceMinor() == null
                || plan.getPriceMinor() < 0
                || !validCurrency
                || plan.getBillingInterval() == null
                || plan.getBillingIntervalCount() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Published plan has invalid checkout terms");
        }

        Map<String, PlanEntitlement> byKey = new HashMap<>();
        for (PlanEntitlement entitlement : entitlements) {
            if (byKey.put(entitlement.getEntitlementKey(), entitlement) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Published plan has duplicate entitlements");
            }
        }
        if (byKey.size() != PlanFeatureKey.values().length) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Published plan has incomplete entitlements");
        }
        for (PlanFeatureKey feature : PlanFeatureKey.values()) {
            PlanEntitlement entitlement = byKey.get(feature.key());
            if (entitlement == null || entitlement.getEntitlementType() != feature.type()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Published plan has invalid entitlements");
            }
            boolean validValue = feature.type() == EntitlementType.BOOLEAN
                    ? entitlement.getBooleanValue() != null && entitlement.getNumericValue() == null
                    : entitlement.getBooleanValue() == null
                    && entitlement.getNumericValue() != null
                    && entitlement.getNumericValue() >= 0;
            if (!validValue) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Published plan has invalid entitlements");
            }
        }
    }

    private String mockEventId(String merchantTransactionId, PaymentStatus status) {
        return "mock-" + merchantTransactionId + "-" + status.name();
    }

    static String generateMerchantTransactionId() {
        UUID uuid = UUID.randomUUID();
        byte[] bytes = ByteBuffer.allocate(Long.BYTES * 2)
                .putLong(uuid.getMostSignificantBits())
                .putLong(uuid.getLeastSignificantBits())
                .array();
        return new BigInteger(1, bytes).toString(Character.MAX_RADIX);
    }

    private void validateSupportedPlanTransition(
            List<UserSubscription> activeSubscriptions,
            SubscriptionPlan targetPlan
    ) {
        for (UserSubscription active : activeSubscriptions) {
            Long activePrice = active.getPriceMinor();
            if (activePrice == null || activePrice <= 0L) {
                continue;
            }
            if (targetPlan.getPriceMinor() != null && targetPlan.getPriceMinor() == 0L) {
                throw conflict("Downgrading from an active paid subscription to a free plan is not supported");
            }
            if (active.getCurrency() != null && targetPlan.getCurrency() != null
                    && active.getCurrency().equalsIgnoreCase(targetPlan.getCurrency())
                    && isLowerTierPlan(targetPlan, active)) {
                throw conflict("Downgrading while a higher-tier paid subscription is active is not supported");
            }
        }
    }

    private static boolean isLowerTierPlan(SubscriptionPlan targetPlan, UserSubscription activeSubscription) {
        if (targetPlan.getPriceMinor() == null || activeSubscription.getPriceMinor() == null) {
            return false;
        }
        if (isCreatorPlan(targetPlan) && isCreatorPlan(activeSubscription.getPlan())) {
            return false;
        }
        if (targetPlan.getBillingInterval() == activeSubscription.getBillingInterval()
                && targetPlan.getBillingIntervalCount() == activeSubscription.getBillingIntervalCount()) {
            return targetPlan.getPriceMinor() < activeSubscription.getPriceMinor();
        }
        long targetDays = intervalDays(targetPlan.getBillingInterval()) * Math.max(1, targetPlan.getBillingIntervalCount());
        long activeDays = intervalDays(activeSubscription.getBillingInterval()) * Math.max(1, activeSubscription.getBillingIntervalCount());
        BigInteger targetNormalized = BigInteger.valueOf(targetPlan.getPriceMinor()).multiply(BigInteger.valueOf(activeDays));
        BigInteger activeNormalized = BigInteger.valueOf(activeSubscription.getPriceMinor()).multiply(BigInteger.valueOf(targetDays));
        return targetNormalized.compareTo(activeNormalized) < 0;
    }

    private static boolean isCreatorPlan(SubscriptionPlan plan) {
        return plan != null && plan.getCode() != null && plan.getCode().startsWith("CREATOR_");
    }

    private static long intervalDays(com.autodm.enums.BillingInterval interval) {
        if (interval == null) {
            return 30L;
        }
        return switch (interval) {
            case DAY -> 1L;
            case WEEK -> 7L;
            case MONTH -> 30L;
            case YEAR -> 365L;
        };
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    public record CheckoutRecord(PaymentTransaction payment, boolean created) {
    }
}
