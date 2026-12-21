package com.autodm.service;

import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserRole;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Service
public class SubscriptionService {

    private final UserRepository userRepository;
    private final SubscriptionPlanRepository planRepository;
    private final UserSubscriptionRepository subscriptionRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final Environment environment;
    private final Clock clock;

    public SubscriptionService(
            UserRepository userRepository,
            SubscriptionPlanRepository planRepository,
            UserSubscriptionRepository subscriptionRepository,
            Clock clock
    ) {
        this(userRepository, planRepository, subscriptionRepository, null, null, clock);
    }

    @Autowired
    public SubscriptionService(
            UserRepository userRepository,
            SubscriptionPlanRepository planRepository,
            UserSubscriptionRepository subscriptionRepository,
            PaymentTransactionRepository paymentRepository,
            Environment environment,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.paymentRepository = paymentRepository;
        this.environment = environment;
        this.clock = clock;
    }

    @Transactional
    public UserSubscription assignPublishedPlan(Long userId, Long planId) {
        Instant now = clock.instant();
        Instant startsAt = now.truncatedTo(ChronoUnit.SECONDS);

        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        SubscriptionPlan plan = planRepository.findByIdAndPublishedTrue(planId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Published plan not found"));

        validatePlan(plan);
        subscriptionRepository.expireActiveSubscriptionsForUser(user.getId(), now);

        Instant expiresAt = calculateExpiry(startsAt, plan.getBillingInterval(), plan.getBillingIntervalCount());
        if (!subscriptionRepository.findOverlappingActiveByUserId(user.getId(), now, expiresAt).isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "User already has an overlapping active subscription"
            );
        }

        UserSubscription subscription = UserSubscription.builder()
                .user(user)
                .plan(plan)
                .priceMinor(plan.getPriceMinor())
                .currency(plan.getCurrency())
                .billingInterval(plan.getBillingInterval())
                .billingIntervalCount(plan.getBillingIntervalCount())
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(startsAt)
                .expiresAt(expiresAt)
                .build();

        validateSubscription(subscription, now);
        return subscriptionRepository.saveAndFlush(subscription);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UserSubscription activateFromVerifiedPayment(Long paymentId, Long userId) {
        if (paymentRepository == null) {
            throw new IllegalStateException("Payment repository is unavailable for activation");
        }
        Instant now = clock.instant();
        Instant startsAt = now.truncatedTo(ChronoUnit.SECONDS);

        // Lock User before PaymentTransaction to maintain consistent lock ordering with checkout.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.isDeleted() || user.isSuspended()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot activate subscription for a deleted or suspended account"
            );
        }
        PaymentTransaction payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));

        if (!payment.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment does not belong to user");
        }
        if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only verified successful payments can activate a subscription"
            );
        }
        if (payment.getActivatedSubscription() != null) {
            return payment.getActivatedSubscription();
        }
        if (payment.getProvider() == PaymentProvider.MOCK && isProductionProfile()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Mock payments cannot activate production subscriptions"
            );
        }

        validatePaymentSnapshots(payment);
        subscriptionRepository.expireActiveSubscriptionsForUser(user.getId(), now);

        Instant paymentTime = payment.getCompletedAt() != null ? payment.getCompletedAt() : payment.getCreatedAt();
        if (paymentTime != null) {
            List<UserSubscription> history = subscriptionRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId());
            for (UserSubscription existing : history) {
                if (existing.getStatus() == SubscriptionStatus.INCOMPLETE) {
                    continue;
                }
                if (existing.getStartsAt() != null && existing.getStartsAt().isAfter(paymentTime)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Delayed payment cannot overwrite a newer subscription"
                    );
                }
                boolean coveredAtPaymentTime = existing.getStartsAt() != null
                        && !existing.getStartsAt().isAfter(paymentTime)
                        && (existing.getExpiresAt() == null || existing.getExpiresAt().isAfter(paymentTime));
                if (coveredAtPaymentTime
                        && existing.getStatus() != SubscriptionStatus.CANCELED
                        && existing.getPlan() != null
                        && payment.getPlan() != null
                        && existing.getPlan().getId().equals(payment.getPlan().getId())) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Payment conflicts with an active subscription for the same plan"
                    );
                }
            }
        }

        Duration remainingPaidValidity = Duration.ZERO;
        List<UserSubscription> currentActive = subscriptionRepository.findCurrentByUserId(
                user.getId(),
                SubscriptionStatus.ACTIVE,
                now
        );
        for (UserSubscription active : currentActive) {
            if (active.getPriceMinor() != null
                    && active.getPriceMinor() > 0L
                    && active.getExpiresAt() != null
                    && active.getExpiresAt().isAfter(startsAt)) {
                Duration activeRemaining = Duration.between(startsAt, active.getExpiresAt());
                if (activeRemaining.compareTo(remainingPaidValidity) > 0) {
                    remainingPaidValidity = activeRemaining;
                }
            }
        }

        subscriptionRepository.cancelActiveSubscriptionsForUser(user.getId());

        Instant expiresAt = calculateExpiry(
                startsAt,
                payment.getBillingIntervalSnapshot(),
                payment.getBillingIntervalCountSnapshot()
        ).plus(remainingPaidValidity);
        if (!subscriptionRepository.findOverlappingActiveByUserId(user.getId(), startsAt, expiresAt).isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "User already has an active subscription"
            );
        }

        UserSubscription subscription = UserSubscription.builder()
                .user(user)
                .plan(payment.getPlan())
                .priceMinor(payment.getPriceMinorSnapshot())
                .currency(payment.getCurrencySnapshot())
                .billingInterval(payment.getBillingIntervalSnapshot())
                .billingIntervalCount(payment.getBillingIntervalCountSnapshot())
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(startsAt)
                .expiresAt(expiresAt)
                .build();

        validateSubscription(subscription, now);
        UserSubscription saved = subscriptionRepository.saveAndFlush(subscription);
        payment.setActivatedSubscription(saved);
        paymentRepository.saveAndFlush(payment);
        return saved;
    }

    @Transactional
    public Optional<UserSubscription> ensureDefaultFreeSubscriptionIfEligible(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }

        Instant now = clock.instant();
        Instant startsAt = now.truncatedTo(ChronoUnit.SECONDS);

        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (!isEligibleForDefaultFreePlan(user)) {
            return Optional.empty();
        }

        subscriptionRepository.expireActiveSubscriptionsForUser(user.getId(), now);
        Optional<UserSubscription> existingActive = findSingleCurrentActiveSubscription(user.getId(), now);
        if (existingActive.isPresent()) {
            return existingActive;
        }

        Optional<SubscriptionPlan> freePlanOpt = planRepository.findByDefaultPlanTrueAndPublishedTrue();
        if (freePlanOpt.isEmpty()) {
            return Optional.empty();
        }
        SubscriptionPlan freePlan = freePlanOpt.get();
        if (!freePlan.isActive() || freePlan.isEnterprise()
                || freePlan.getPriceMinor() == null || freePlan.getPriceMinor() != 0L) {
            return Optional.empty();
        }
        validatePlan(freePlan);

        Instant expiresAt = calculateExpiry(startsAt, freePlan.getBillingInterval(), freePlan.getBillingIntervalCount());
        if (!subscriptionRepository.findOverlappingActiveByUserId(user.getId(), startsAt, expiresAt).isEmpty()) {
            return Optional.empty();
        }

        UserSubscription subscription = UserSubscription.builder()
                .user(user)
                .plan(freePlan)
                .priceMinor(0L)
                .currency(freePlan.getCurrency())
                .billingInterval(freePlan.getBillingInterval())
                .billingIntervalCount(freePlan.getBillingIntervalCount())
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(startsAt)
                .expiresAt(expiresAt)
                .build();

        validateSubscription(subscription, now);
        return Optional.of(subscriptionRepository.saveAndFlush(subscription));
    }

    @Transactional(readOnly = true)
    public Optional<UserSubscription> getCurrentActiveSubscription(Long userId) {
        return findSingleCurrentActiveSubscription(userId, clock.instant());
    }

    @Transactional
    public int expireSubscriptions() {
        Instant now = clock.instant();
        List<Long> affectedUserIds = subscriptionRepository.findActiveUserIdsExpiringAtOrBefore(now);
        int expiredCount = subscriptionRepository.expireActiveSubscriptions(now);
        if (expiredCount > 0) {
            for (Long userId : affectedUserIds) {
                ensureDefaultFreeSubscriptionIfEligible(userId);
            }
        }
        return expiredCount;
    }

    private boolean isEligibleForDefaultFreePlan(User user) {
        return user.getRole() == UserRole.USER && !user.isSuspended() && !user.isDeleted();
    }

    private Optional<UserSubscription> findSingleCurrentActiveSubscription(Long userId, Instant now) {
        List<UserSubscription> subscriptions = findCurrentActiveSubscription(userId, now);
        if (subscriptions.size() > 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Multiple active subscriptions found for user"
            );
        }
        return subscriptions.stream().findFirst();
    }

    private List<UserSubscription> findCurrentActiveSubscription(Long userId, Instant now) {
        return subscriptionRepository.findCurrentByUserId(userId, SubscriptionStatus.ACTIVE, now);
    }

    private void validatePlan(SubscriptionPlan plan) {
        if (!plan.isPublished()
                || plan.getPriceMinor() == null || plan.getPriceMinor() < 0
                || plan.getCurrency() == null || !plan.getCurrency().matches("[A-Z]{3}")
                || plan.getBillingInterval() == null || plan.getBillingIntervalCount() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Published plan has invalid billing details");
        }
    }

    private void validatePaymentSnapshots(PaymentTransaction payment) {
        if (payment.getPriceMinorSnapshot() == null || payment.getPriceMinorSnapshot() < 0
                || payment.getCurrencySnapshot() == null || !payment.getCurrencySnapshot().matches("[A-Z]{3}")
                || payment.getBillingIntervalSnapshot() == null
                || payment.getBillingIntervalCountSnapshot() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment has invalid billing snapshots");
        }
    }

    private boolean isProductionProfile() {
        if (environment == null) {
            return false;
        }
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile) || "production".equalsIgnoreCase(profile));
    }

    private Instant calculateExpiry(Instant startsAt, BillingInterval interval, int intervalCount) {
        try {
            ZonedDateTime start = startsAt.atZone(ZoneOffset.UTC);
            return switch (interval) {
                case DAY -> start.plusDays(intervalCount).toInstant();
                case WEEK -> start.plusWeeks(intervalCount).toInstant();
                case MONTH -> start.plusMonths(intervalCount).toInstant();
                case YEAR -> start.plusYears(intervalCount).toInstant();
            };
        } catch (DateTimeException | ArithmeticException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Plan billing interval is out of range", ex);
        }
    }

    private void validateSubscription(UserSubscription subscription, Instant now) {
        if (subscription.getStatus() != SubscriptionStatus.ACTIVE
                || subscription.getStartsAt() == null
                || subscription.getStartsAt().isAfter(now)
                || subscription.getExpiresAt() == null
                || !subscription.getExpiresAt().isAfter(subscription.getStartsAt())) {
            throw new IllegalStateException("New subscription has invalid start time, status, or expiry");
        }
    }
}
