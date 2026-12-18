package com.autodm.service;

import com.autodm.config.PaymentProperties;
import com.autodm.entity.PaymentEntitlementSnapshot;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentProviderMode;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.PaymentEntitlementSnapshotRepository;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SubscriptionActivationUnitTest {

    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    @Test
    void rejectsMockPaymentActivationInProductionProfile() {
        UserRepository userRepo = mock(UserRepository.class);
        PaymentTransactionRepository paymentRepo = mock(PaymentTransactionRepository.class);
        UserSubscriptionRepository subRepo = mock(UserSubscriptionRepository.class);
        MockEnvironment env = new MockEnvironment().withProperty("app.payment.provider", "MOCK");
        env.setActiveProfiles("prod");

        SubscriptionService service = new SubscriptionService(
                userRepo, mock(SubscriptionPlanRepository.class), subRepo,
                paymentRepo, env, Clock.fixed(NOW, ZoneOffset.UTC)
        );

        User user = User.builder().id(1L).email("u@example.test").passwordHash("x").build();
        PaymentTransaction mockTx = PaymentTransaction.builder()
                .id(10L).user(user).provider(PaymentProvider.MOCK).status(PaymentStatus.SUCCEEDED)
                .priceMinorSnapshot(1299L).currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH).billingIntervalCountSnapshot(1)
                .build();

        when(userRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(paymentRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(mockTx));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.activateFromVerifiedPayment(10L, 1L)
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(subRepo);
    }

    @Test
    void rejectsActivationForNonSucceededPaymentAndPreservesExistingActiveSubscription() {
        UserRepository userRepo = mock(UserRepository.class);
        PaymentTransactionRepository paymentRepo = mock(PaymentTransactionRepository.class);
        UserSubscriptionRepository subRepo = mock(UserSubscriptionRepository.class);

        SubscriptionService service = new SubscriptionService(
                userRepo, mock(SubscriptionPlanRepository.class), subRepo,
                paymentRepo, new MockEnvironment(), Clock.fixed(NOW, ZoneOffset.UTC)
        );

        User user = User.builder().id(1L).email("u@example.test").passwordHash("x").build();
        SubscriptionPlan plan = SubscriptionPlan.builder().id(2L).name("Pro").build();
        PaymentTransaction failedTx = PaymentTransaction.builder()
                .id(10L).user(user).plan(plan).provider(PaymentProvider.PAYU).status(PaymentStatus.FAILED)
                .priceMinorSnapshot(1299L).currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH).billingIntervalCountSnapshot(1)
                .build();

        when(userRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(paymentRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(failedTx));

        ResponseStatusException nonSucceeded = assertThrows(
                ResponseStatusException.class,
                () -> service.activateFromVerifiedPayment(10L, 1L)
        );
        assertEquals(HttpStatus.CONFLICT, nonSucceeded.getStatusCode());

        PaymentTransaction succeededTx = PaymentTransaction.builder()
                .id(11L).user(user).plan(plan).provider(PaymentProvider.PAYU).status(PaymentStatus.SUCCEEDED)
                .priceMinorSnapshot(1299L).currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH).billingIntervalCountSnapshot(1)
                .build();
        when(paymentRepo.findByIdForUpdate(11L)).thenReturn(Optional.of(succeededTx));
        when(subRepo.findOverlappingActiveByUserId(eq(1L), any(), any()))
                .thenReturn(List.of(UserSubscription.builder().id(99L).status(SubscriptionStatus.ACTIVE).build()));

        ResponseStatusException existingActive = assertThrows(
                ResponseStatusException.class,
                () -> service.activateFromVerifiedPayment(11L, 1L)
        );
        assertEquals(HttpStatus.CONFLICT, existingActive.getStatusCode());
        verify(subRepo, never()).saveAndFlush(any());
    }

    @Test
    void entitlementServiceUsesPurchasedSnapshotsBeforeCurrentPlanEntitlements() {
        SubscriptionService subscriptionService = mock(SubscriptionService.class);
        PlanEntitlementRepository planEntRepo = mock(PlanEntitlementRepository.class);
        PaymentTransactionRepository paymentRepo = mock(PaymentTransactionRepository.class);
        PaymentEntitlementSnapshotRepository snapshotRepo = mock(PaymentEntitlementSnapshotRepository.class);

        EntitlementService entitlementService = new EntitlementService(
                subscriptionService, planEntRepo, paymentRepo, snapshotRepo
        );

        SubscriptionPlan plan = SubscriptionPlan.builder().id(2L).name("Pro").build();
        UserSubscription sub = UserSubscription.builder().id(50L).plan(plan).status(SubscriptionStatus.ACTIVE).build();
        PaymentTransaction payment = PaymentTransaction.builder().id(10L).plan(plan).activatedSubscription(sub).build();

        PaymentEntitlementSnapshot snapshot = PaymentEntitlementSnapshot.builder()
                .paymentTransaction(payment)
                .entitlementKey("monthly_dm")
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(1000L)
                .build();

        when(subscriptionService.getCurrentActiveSubscription(1L)).thenReturn(Optional.of(sub));
        when(paymentRepo.findByActivatedSubscription_Id(50L)).thenReturn(Optional.of(payment));
        when(snapshotRepo.findByPaymentTransaction_IdAndEntitlementKey(10L, "monthly_dm"))
                .thenReturn(Optional.of(snapshot));
        when(snapshotRepo.findAllByPaymentTransaction_IdOrderByEntitlementKeyAsc(10L))
                .thenReturn(List.of(snapshot));

        EntitlementResult<Long> limit = entitlementService.getNumericLimit(1L, "monthly_dm");
        EntitlementResult<List<PlanEntitlement>> all = entitlementService.getPlanEntitlements(1L);

        assertEquals(1000L, limit.value().orElseThrow());
        assertEquals(1, all.value().orElseThrow().size());
        assertEquals(1000L, all.value().orElseThrow().get(0).getNumericValue());
        verifyNoInteractions(planEntRepo);

        // Missing snapshot must NEVER fall back to current plan entitlements
        when(snapshotRepo.findByPaymentTransaction_IdAndEntitlementKey(10L, "missing_key"))
                .thenReturn(Optional.empty());
        EntitlementResult<Long> missing = entitlementService.getNumericLimit(1L, "missing_key");
        assertEquals(EntitlementResult.Status.MISSING_ENTITLEMENT, missing.status());
        verifyNoInteractions(planEntRepo);
    }

    @Test
    void reconciliationRetriesPendingActivationsAndHandlesErrorsGracefully() {
        PaymentProperties props = new PaymentProperties();
        props.setProvider(PaymentProviderMode.PAYU);
        PaymentTransactionRepository paymentRepo = mock(PaymentTransactionRepository.class);
        SubscriptionService subService = mock(SubscriptionService.class);

        PaymentReconciliationService reconciliationService = new PaymentReconciliationService(
                props, paymentRepo, mock(PaymentPersistenceService.class),
                List.of(), subService, Clock.fixed(NOW, ZoneOffset.UTC)
        );

        User user = User.builder().id(1L).build();
        PaymentTransaction okTx = PaymentTransaction.builder().id(10L).user(user).status(PaymentStatus.SUCCEEDED).build();
        PaymentTransaction errTx = PaymentTransaction.builder().id(11L).user(user).status(PaymentStatus.SUCCEEDED).build();

        when(paymentRepo.findActivationCandidates(eq(PaymentStatus.SUCCEEDED), any(Pageable.class)))
                .thenReturn(List.of(okTx, errTx));
        when(subService.activateFromVerifiedPayment(11L, 1L))
                .thenThrow(new IllegalStateException("transient failure"));

        var summary = reconciliationService.reconcilePendingActivations();
        assertEquals(2, summary.checked());
        assertEquals(1, summary.activated());
        assertEquals(1, summary.errors());
    }
}
