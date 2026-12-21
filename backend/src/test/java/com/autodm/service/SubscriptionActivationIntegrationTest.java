package com.autodm.service;

import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.PaymentResponse;
import com.autodm.dto.PayuCallbackPayload;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.gateway.PayUPaymentGateway;
import com.autodm.gateway.PayuHashGenerator;
import com.autodm.repository.PaymentEntitlementSnapshotRepository;
import com.autodm.repository.PaymentEventRepository;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "app.payment.provider=PAYU",
        "app.payment.payu.environment=TEST",
        "app.payment.payu.test-key=test-key",
        "app.payment.payu.test-salt=test-salt",
        "app.payment.payu.test-success-url=https://creatorflow.example/api/payments/payu/callback/success",
        "app.payment.payu.test-failure-url=https://creatorflow.example/api/payments/payu/callback/failure"
})
@ActiveProfiles("test")
class SubscriptionActivationIntegrationTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private EntitlementService entitlementService;

    @Autowired
    private PaymentReconciliationService reconciliationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private PlanEntitlementRepository planEntitlementRepository;

    @Autowired
    private PaymentTransactionRepository paymentRepository;

    @Autowired
    private PaymentEventRepository paymentEventRepository;

    @Autowired
    private PaymentEntitlementSnapshotRepository entitlementSnapshotRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private PayUPaymentGateway payuGateway;

    private User user;
    private SubscriptionPlan plan;

    @BeforeEach
    void setUp() throws java.sql.SQLException {
        cleanDatabase();
        when(payuGateway.provider()).thenReturn(com.autodm.enums.PaymentProvider.PAYU);
        when(payuGateway.payuEnvironment()).thenReturn(com.autodm.enums.PayuEnvironment.TEST);
        when(payuGateway.isConfigured()).thenReturn(true);
        when(payuGateway.isConfigured(any())).thenReturn(true);
        when(payuGateway.matchesMerchantKey(any(), any())).thenReturn(true);
        when(payuGateway.isValidReverseHash(any(), any())).thenReturn(true);
        when(payuGateway.initiate(any())).thenAnswer(inv -> {
            com.autodm.dto.PaymentGatewayRequest req = inv.getArgument(0);
            return new com.autodm.dto.PaymentGatewayInitiation(
                    req.merchantTransactionId(),
                    "https://test.payu.in/_payment",
                    java.util.Map.of("txnid", req.merchantTransactionId())
            );
        });

        user = userRepository.saveAndFlush(User.builder()
                .email("payu-user-" + UUID.randomUUID() + "@example.com")
                .passwordHash("hashed")
                .emailVerified(true)
                .build());

        plan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("Creator Pro")
                .priceMinor(1299L)
                .currency("INR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());

        for (PlanFeatureKey key : PlanFeatureKey.values()) {
            planEntitlementRepository.saveAndFlush(PlanEntitlement.builder()
                    .plan(plan)
                    .entitlementKey(key.key())
                    .entitlementType(key.type())
                    .booleanValue(key.type() == EntitlementType.BOOLEAN ? Boolean.TRUE : null)
                    .numericValue(key.type() == EntitlementType.INTEGER ? 500L : null)
                    .build());
        }
    }

    @AfterEach
    void tearDown() throws java.sql.SQLException {
        cleanDatabase();
    }

    @Test
    void activatesSubscriptionFromPurchasedSnapshotsEvenAfterPlanTermsChange() {
        PaymentResponse checkout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(plan.getId(), "payu-idem-1", "Ava", "9876543210")
        ).payment();

        // Mutate plan price, interval, and entitlements after checkout
        plan.setPriceMinor(9999L);
        plan.setBillingInterval(BillingInterval.YEAR);
        plan.setBillingIntervalCount(2);
        planRepository.saveAndFlush(plan);

        PlanEntitlement monthlyDm = planEntitlementRepository
                .findByPlan_IdAndEntitlementKey(plan.getId(), "monthly_dm")
                .orElseThrow();
        monthlyDm.setNumericValue(50L);
        planEntitlementRepository.saveAndFlush(monthlyDm);

        when(payuGateway.verify(any(), any())).thenReturn(PaymentStatus.SUCCEEDED);
        PaymentResponse callback = paymentService.processPayuCallback(
                callbackPayload(checkout.merchantTransactionId(), "12.99", "success", "mih-100"),
                "webhook"
        );

        assertEquals(PaymentStatus.SUCCEEDED, callback.status());

        PaymentTransaction persisted = paymentRepository
                .findByMerchantTransactionId(checkout.merchantTransactionId())
                .orElseThrow();
        assertNotNull(persisted.getActivatedSubscription());

        UserSubscription active = subscriptionService.getCurrentActiveSubscription(user.getId()).orElseThrow();
        assertEquals(persisted.getActivatedSubscription().getId(), active.getId());
        assertEquals(1299L, active.getPriceMinor());
        assertEquals("INR", active.getCurrency());
        assertEquals(BillingInterval.MONTH, active.getBillingInterval());
        assertEquals(1, active.getBillingIntervalCount());
        assertEquals(SubscriptionStatus.ACTIVE, active.getStatus());
        assertEquals(
                active.getStartsAt().atZone(ZoneOffset.UTC).plusMonths(1).toInstant(),
                active.getExpiresAt()
        );

        // EntitlementService must return purchased snapshot (500), not mutated plan value (50)
        assertEquals(500L, entitlementService.getNumericLimit(user.getId(), "monthly_dm").value().orElseThrow());
    }

    @Test
    void failedPaymentDoesNotActivateAndConcurrentCallbacksCreateSingleSubscription() throws Exception {
        PaymentResponse failedCheckout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(plan.getId(), "payu-idem-fail", "Ava", "9876543210")
        ).payment();
        when(payuGateway.verify(any(), any())).thenReturn(PaymentStatus.FAILED);
        paymentService.processPayuCallback(
                callbackPayload(failedCheckout.merchantTransactionId(), "12.99", "failure", "mih-fail"),
                "callback.failure"
        );
        assertTrue(subscriptionRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId()).isEmpty());

        PaymentResponse checkout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(plan.getId(), "payu-idem-concurrent", "Ava", "9876543210")
        ).payment();
        when(payuGateway.verify(any(), any())).thenReturn(PaymentStatus.SUCCEEDED);

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PaymentResponse>> futures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return paymentService.processPayuCallback(
                        callbackPayload(checkout.merchantTransactionId(), "12.99", "success", "mih-conc"),
                        "webhook"
                );
            }));
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<PaymentResponse> future : futures) {
            assertEquals(PaymentStatus.SUCCEEDED, future.get(10, TimeUnit.SECONDS).status());
        }
        pool.shutdownNow();

        assertEquals(1, subscriptionRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId()).size());
    }

    @Test
    void doesNotSilentlyActivateConflictingPurchaseAfterExpiryAndRecoversNonConflictingPayment() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        UserSubscription existing = subscriptionRepository.saveAndFlush(UserSubscription.builder()
                .user(user)
                .plan(plan)
                .priceMinor(1299L)
                .currency("INR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(now.minusSeconds(600))
                .expiresAt(now.plusSeconds(3600))
                .build());

        PaymentTransaction conflictingPayment = paymentRepository.saveAndFlush(PaymentTransaction.builder()
                .merchantTransactionId("payutxnconflict1")
                .idempotencyKey("idem-conflict-1")
                .user(user)
                .plan(plan)
                .planNameSnapshot(plan.getName())
                .provider(com.autodm.enums.PaymentProvider.PAYU)
                .payuEnvironment(com.autodm.enums.PayuEnvironment.TEST)
                .amountMinor(1299L)
                .currency("INR")
                .priceMinorSnapshot(1299L)
                .currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH)
                .billingIntervalCountSnapshot(1)
                .status(PaymentStatus.SUCCEEDED)
                .completedAt(now.minusSeconds(100))
                .build());

        // Existing active subscription is NOT overwritten
        ResponseStatusException conflict = assertThrows(
                ResponseStatusException.class,
                () -> subscriptionService.activateFromVerifiedPayment(conflictingPayment.getId(), user.getId())
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals(PaymentStatus.SUCCEEDED, paymentRepository.findById(conflictingPayment.getId()).orElseThrow().getStatus());
        assertNull(paymentRepository.findById(conflictingPayment.getId()).orElseThrow().getActivatedSubscription());

        // Even after the covering subscription expires (at now - 5s), the conflicting purchase (at now - 100s) is NOT silently activated
        existing.setStatus(SubscriptionStatus.EXPIRED);
        existing.setExpiresAt(now.minusSeconds(5));
        subscriptionRepository.saveAndFlush(existing);

        var conflictSummary = reconciliationService.reconcilePendingActivations();
        assertEquals(1, conflictSummary.checked());
        assertEquals(0, conflictSummary.activated());
        assertEquals(1, conflictSummary.errors());
        assertNull(paymentRepository.findById(conflictingPayment.getId()).orElseThrow().getActivatedSubscription());

        // A non-conflicting SUCCEEDED payment (after expiry) IS recovered by reconciliation
        PaymentTransaction recoverable = paymentRepository.saveAndFlush(PaymentTransaction.builder()
                .merchantTransactionId("payutxnrecover1")
                .idempotencyKey("idem-recover-1")
                .user(user)
                .plan(plan)
                .planNameSnapshot(plan.getName())
                .provider(com.autodm.enums.PaymentProvider.PAYU)
                .payuEnvironment(com.autodm.enums.PayuEnvironment.TEST)
                .amountMinor(1299L)
                .currency("INR")
                .priceMinorSnapshot(1299L)
                .currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH)
                .billingIntervalCountSnapshot(1)
                .status(PaymentStatus.SUCCEEDED)
                .completedAt(now)
                .build());

        var recoverSummary = reconciliationService.reconcilePendingActivations();
        assertEquals(1, recoverSummary.activated());
        assertNotNull(paymentRepository.findById(recoverable.getId()).orElseThrow().getActivatedSubscription());
        assertEquals(SubscriptionStatus.ACTIVE, subscriptionService.getCurrentActiveSubscription(user.getId()).orElseThrow().getStatus());
    }

    @Test
    void preventsUnsupportedDowngradeBeforePaymentAndReturnsActivatedSubscriptionOnUpgrade() {
        SubscriptionPlan advancedPlan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("Advanced")
                .priceMinor(2499L)
                .currency("INR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
        for (PlanFeatureKey key : PlanFeatureKey.values()) {
            planEntitlementRepository.saveAndFlush(PlanEntitlement.builder()
                    .plan(advancedPlan)
                    .entitlementKey(key.key())
                    .entitlementType(key.type())
                    .booleanValue(key.type() == EntitlementType.BOOLEAN ? Boolean.TRUE : null)
                    .numericValue(key.type() == EntitlementType.INTEGER ? 2000L : null)
                    .build());
        }

        // Start on Pro (1299) and upgrade to Advanced (2499)
        PaymentResponse proCheckout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(plan.getId(), "idem-pro-1", "Ava", "9876543210")
        ).payment();
        when(payuGateway.verify(any(), any())).thenReturn(PaymentStatus.SUCCEEDED);
        PaymentResponse proCallback = paymentService.processPayuCallback(
                callbackPayload(proCheckout.merchantTransactionId(), "12.99", "success", "mih-pro-1"),
                "webhook"
        );
        assertNotNull(proCallback.activatedSubscriptionId());

        PaymentResponse advCheckout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(advancedPlan.getId(), "idem-adv-1", "Ava", "9876543210")
        ).payment();
        PaymentResponse advCallback = paymentService.processPayuCallback(
                callbackPayload(advCheckout.merchantTransactionId(), "24.99", "success", "mih-adv-1"),
                "webhook"
        );
        assertNotNull(advCallback.activatedSubscriptionId());
        assertEquals(advancedPlan.getId(), subscriptionService.getCurrentActiveSubscription(user.getId()).orElseThrow().getPlan().getId());

        // Attempting to downgrade to Pro while Advanced is active is rejected before payment
        ResponseStatusException downgradeBlocked = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.createCheckout(
                        user.getEmail(),
                        new CheckoutRequest(plan.getId(), "idem-downgrade-1", "Ava", "9876543210")
                )
        );
        assertEquals(HttpStatus.CONFLICT, downgradeBlocked.getStatusCode());
        assertEquals(advancedPlan.getId(), subscriptionService.getCurrentActiveSubscription(user.getId()).orElseThrow().getPlan().getId());
    }

    @Test
    void delayedSuccessAfterLocalCancellationRecoversAndOlderPaymentRecordsAdminConflict() {
        PaymentResponse checkout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(plan.getId(), "idem-delayed-1", "Ava", "9876543210")
        ).payment();

        // Gateway says Not Found -> local cancellation allowed
        when(payuGateway.verifyDetailed(any(), any()))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.PENDING, false));
        PaymentResponse cancelled = paymentService.cancelPendingCheckout(user.getEmail(), checkout.merchantTransactionId());
        assertEquals(PaymentStatus.CANCELLED, cancelled.status());

        // Delayed verified SUCCEEDED callback arrives -> must NOT be discarded, must activate!
        when(payuGateway.verifyDetailed(any(), any()))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.SUCCEEDED, true));
        when(payuGateway.verify(any(), any())).thenReturn(PaymentStatus.SUCCEEDED);
        PaymentResponse recovered = paymentService.processPayuCallback(
                callbackPayload(checkout.merchantTransactionId(), "12.99", "success", "mih-delayed-1"),
                "webhook"
        );
        assertEquals(PaymentStatus.SUCCEEDED, recovered.status());
        assertNotNull(recovered.activatedSubscriptionId());

        // Now create an older payment whose completedAt is before the active subscription's startsAt
        UserSubscription currentSub = subscriptionService.getCurrentActiveSubscription(user.getId()).orElseThrow();
        PaymentTransaction olderPayment = paymentRepository.saveAndFlush(PaymentTransaction.builder()
                .merchantTransactionId("payutxnolder1")
                .idempotencyKey("idem-older-1")
                .user(user)
                .plan(plan)
                .planNameSnapshot(plan.getName())
                .provider(com.autodm.enums.PaymentProvider.PAYU)
                .payuEnvironment(com.autodm.enums.PayuEnvironment.TEST)
                .amountMinor(1299L)
                .currency("INR")
                .priceMinorSnapshot(1299L)
                .currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH)
                .billingIntervalCountSnapshot(1)
                .status(PaymentStatus.PENDING)
                .build());
        // Simulate callback for the older payment; activation must fail with conflict and record event without overwriting currentSub
        when(payuGateway.verify(any(), any())).thenReturn(PaymentStatus.SUCCEEDED);
        PaymentResponse olderResp = paymentService.processPayuCallback(
                callbackPayload(olderPayment.getMerchantTransactionId(), "12.99", "success", "mih-older-1"),
                "webhook"
        );
        assertEquals(PaymentStatus.SUCCEEDED, olderResp.status());
        assertNull(olderResp.activatedSubscriptionId());
        assertEquals(currentSub.getId(), subscriptionService.getCurrentActiveSubscription(user.getId()).orElseThrow().getId());
        assertTrue(paymentEventRepository.findByProviderAndProviderEventId(
                com.autodm.enums.PaymentProvider.PAYU,
                "activation-conflict-" + olderPayment.getMerchantTransactionId()
        ).isPresent());
    }

    @Test
    void cancellationDuringVerificationBlocksWhenGatewayPendingOrSucceeded() {
        PaymentResponse checkout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(plan.getId(), "idem-cancel-guard-1", "Ava", "9876543210")
        ).payment();

        // Gateway has an active pending payment -> cannot cancel
        when(payuGateway.verifyDetailed(any(), any()))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.PENDING, true));
        ResponseStatusException pendingConflict = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.cancelPendingCheckout(user.getEmail(), checkout.merchantTransactionId())
        );
        assertEquals(HttpStatus.CONFLICT, pendingConflict.getStatusCode());
        assertEquals(PaymentStatus.PENDING, paymentRepository.findByMerchantTransactionId(checkout.merchantTransactionId()).orElseThrow().getStatus());

        // Gateway actually succeeded -> cannot cancel, must reconcile & activate
        when(payuGateway.verifyDetailed(any(), any()))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.SUCCEEDED, true));
        ResponseStatusException succeededConflict = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.cancelPendingCheckout(user.getEmail(), checkout.merchantTransactionId())
        );
        assertEquals(HttpStatus.CONFLICT, succeededConflict.getStatusCode());
        PaymentTransaction persisted = paymentRepository.findByMerchantTransactionId(checkout.merchantTransactionId()).orElseThrow();
        assertEquals(PaymentStatus.SUCCEEDED, persisted.getStatus());
        assertNotNull(persisted.getActivatedSubscription());
    }

    private static PayuCallbackPayload callbackPayload(
            String txnid,
            String amount,
            String status,
            String mihpayid
    ) {
        String hash = PayuHashGenerator.paymentResponseHash(
                "test-salt", status, "", "", "", "", "",
                "payu@example.com", "Ava", "Creator Pro", amount, txnid, "test-key", null
        );
        return new PayuCallbackPayload(
                "test-key", txnid, amount, "Creator Pro", "Ava", "payu@example.com",
                status, hash, mihpayid, "INR", null, null, null, null, null, null
        );
    }

    private void cleanDatabase() throws java.sql.SQLException {
        com.autodm.TestDatabaseGuard.assertTestDatabase(jdbcTemplate.getDataSource());
        entitlementSnapshotRepository.deleteAll();
        paymentEventRepository.deleteAll();
        paymentRepository.deleteAll();
        subscriptionRepository.deleteAll();
        planEntitlementRepository.deleteAll();
        planRepository.deleteAll();
        userRepository.deleteAll();
        jdbcTemplate.execute("DELETE FROM admin_audit_logs");
    }
}
