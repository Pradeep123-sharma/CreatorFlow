package com.autodm.service;

import com.autodm.entity.PaymentEntitlementSnapshot;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.EntitlementType;
import com.autodm.repository.PaymentEntitlementSnapshotRepository;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.PlanEntitlementRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class EntitlementService {

    private final SubscriptionService subscriptionService;
    private final PlanEntitlementRepository entitlementRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentEntitlementSnapshotRepository entitlementSnapshotRepository;

    public EntitlementService(
            SubscriptionService subscriptionService,
            PlanEntitlementRepository entitlementRepository
    ) {
        this(subscriptionService, entitlementRepository, null, null);
    }

    @Autowired
    public EntitlementService(
            SubscriptionService subscriptionService,
            PlanEntitlementRepository entitlementRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentEntitlementSnapshotRepository entitlementSnapshotRepository
    ) {
        this.subscriptionService = subscriptionService;
        this.entitlementRepository = entitlementRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.entitlementSnapshotRepository = entitlementSnapshotRepository;
    }

    @Transactional(readOnly = true)
    public EntitlementResult<List<PlanEntitlement>> getPlanEntitlements(Long userId) {
        Optional<UserSubscription> subscription = subscriptionService.getCurrentActiveSubscription(userId);
        if (subscription.isEmpty()) {
            return EntitlementResult.unavailable(EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION);
        }

        Optional<PaymentTransaction> payment = findPurchasedPayment(subscription.get());
        if (payment.isPresent() && entitlementSnapshotRepository != null) {
            List<PlanEntitlement> snapshots = entitlementSnapshotRepository
                    .findAllByPaymentTransaction_IdOrderByEntitlementKeyAsc(payment.get().getId())
                    .stream()
                    .map(snapshot -> toPlanEntitlement(subscription.get(), snapshot))
                    .toList();
            return EntitlementResult.available(snapshots);
        }

        return EntitlementResult.available(
                entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(
                        subscription.get().getPlan().getId()
                )
        );
    }

    @Transactional(readOnly = true)
    public EntitlementResult<Boolean> hasFeature(Long userId, String entitlementKey) {
        String validatedKey = validateEntitlementKey(entitlementKey);
        Optional<UserSubscription> subscription = subscriptionService.getCurrentActiveSubscription(userId);
        if (subscription.isEmpty()) {
            return EntitlementResult.unavailable(EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION);
        }

        Optional<PlanEntitlement> entitlement = findEntitlement(subscription.get(), validatedKey);
        if (entitlement.isEmpty()) {
            return EntitlementResult.unavailable(EntitlementResult.Status.MISSING_ENTITLEMENT);
        }
        if (entitlement.get().getEntitlementType() != EntitlementType.BOOLEAN
                || entitlement.get().getBooleanValue() == null) {
            return EntitlementResult.unavailable(EntitlementResult.Status.TYPE_MISMATCH);
        }

        return EntitlementResult.available(entitlement.get().getBooleanValue());
    }

    @Transactional(readOnly = true)
    public EntitlementResult<Long> getNumericLimit(Long userId, String entitlementKey) {
        String validatedKey = validateEntitlementKey(entitlementKey);
        Optional<UserSubscription> subscription = subscriptionService.getCurrentActiveSubscription(userId);
        if (subscription.isEmpty()) {
            return EntitlementResult.unavailable(EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION);
        }

        Optional<PlanEntitlement> entitlement = findEntitlement(subscription.get(), validatedKey);
        if (entitlement.isEmpty()) {
            return EntitlementResult.unavailable(EntitlementResult.Status.MISSING_ENTITLEMENT);
        }
        if (entitlement.get().getEntitlementType() != EntitlementType.INTEGER
                || entitlement.get().getNumericValue() == null
                || entitlement.get().getNumericValue() < 0) {
            return EntitlementResult.unavailable(EntitlementResult.Status.TYPE_MISMATCH);
        }

        return EntitlementResult.available(entitlement.get().getNumericValue());
    }

    private Optional<PlanEntitlement> findEntitlement(UserSubscription subscription, String validatedKey) {
        Optional<PaymentTransaction> payment = findPurchasedPayment(subscription);
        if (payment.isPresent() && entitlementSnapshotRepository != null) {
            return entitlementSnapshotRepository
                    .findByPaymentTransaction_IdAndEntitlementKey(payment.get().getId(), validatedKey)
                    .map(snapshot -> toPlanEntitlement(subscription, snapshot));
        }
        return entitlementRepository.findByPlan_IdAndEntitlementKey(
                subscription.getPlan().getId(),
                validatedKey
        );
    }

    private Optional<PaymentTransaction> findPurchasedPayment(UserSubscription subscription) {
        if (paymentTransactionRepository == null || subscription.getId() == null) {
            return Optional.empty();
        }
        return paymentTransactionRepository.findByActivatedSubscription_Id(subscription.getId());
    }

    private static PlanEntitlement toPlanEntitlement(
            UserSubscription subscription,
            PaymentEntitlementSnapshot snapshot
    ) {
        return PlanEntitlement.builder()
                .plan(subscription.getPlan())
                .entitlementKey(snapshot.getEntitlementKey())
                .entitlementType(snapshot.getEntitlementType())
                .booleanValue(snapshot.getBooleanValue())
                .numericValue(snapshot.getNumericValue())
                .build();
    }

    private String validateEntitlementKey(String entitlementKey) {
        if (entitlementKey == null || entitlementKey.isBlank()
                || entitlementKey.length() > 100
                || !entitlementKey.equals(entitlementKey.trim())) {
            throw new IllegalArgumentException("Entitlement key must be non-blank and at most 100 characters");
        }
        return entitlementKey;
    }
}
