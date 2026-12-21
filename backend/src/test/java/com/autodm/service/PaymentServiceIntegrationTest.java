package com.autodm.service;

import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.CheckoutResult;
import com.autodm.dto.PaymentResponse;
import com.autodm.entity.PaymentEntitlementSnapshot;
import com.autodm.entity.PaymentEvent;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PaymentEventProcessingStatus;
import com.autodm.enums.PaymentEventVerificationStatus;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.SubscriptionStatus;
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
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "app.payment.provider=MOCK",
        "app.payment.mock.enabled=true"
})
@ActiveProfiles("test")
class PaymentServiceIntegrationTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentPersistenceService persistenceService;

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

    @Autowired
    private DataSource dataSource;

    private User user;
    private SubscriptionPlan plan;
    private boolean safeDatabase;

    @BeforeEach
    void setUp() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Payment service tests must run only on auto_dm_test or auto_dm_test_isolated");
            safeDatabase = true;
        }
        cleanFixtures();
        user = createUser();
        plan = createPlan(true, true);
    }

    @AfterEach
    void cleanUp() {
        if (safeDatabase) {
            cleanFixtures();
        }
    }

    private void cleanFixtures() {
        String testUsers = "%payment-service-%@example.com";
        String testPlans = "payment-service-plan-%";
        jdbcTemplate.update("""
                DELETE FROM payment_events
                WHERE payment_transaction_id IN (
                    SELECT id FROM payment_transactions
                    WHERE user_id IN (SELECT id FROM users WHERE email LIKE ?)
                )
                """, testUsers);
        jdbcTemplate.update("""
                DELETE FROM payment_entitlement_snapshots
                WHERE payment_transaction_id IN (
                    SELECT id FROM payment_transactions
                    WHERE user_id IN (SELECT id FROM users WHERE email LIKE ?)
                )
                """, testUsers);
        jdbcTemplate.update("""
                DELETE FROM payment_transactions
                WHERE user_id IN (SELECT id FROM users WHERE email LIKE ?)
                """, testUsers);
        jdbcTemplate.update("""
                DELETE FROM user_subscriptions
                WHERE user_id IN (SELECT id FROM users WHERE email LIKE ?)
                """, testUsers);
        jdbcTemplate.update("""
                DELETE FROM plan_entitlements
                WHERE plan_id IN (SELECT id FROM subscription_plans WHERE name LIKE ?)
                """, testPlans);
        jdbcTemplate.update("DELETE FROM subscription_plans WHERE name LIKE ?", testPlans);
        jdbcTemplate.update("DELETE FROM users WHERE email LIKE ?", testUsers);
    }

    @Test
    void createsCheckoutWithServerCalculatedTermsAndEntitlementSnapshots() {
        CheckoutResult checkout = createCheckout("checkout-create");
        PaymentResponse response = checkout.payment();

        assertTrue(checkout.created());
        assertEquals(PaymentProvider.MOCK, response.provider());
        assertEquals(PaymentStatus.PENDING, response.status());
        assertEquals(1299L, response.amountMinor());
        assertEquals("USD", response.currency());
        assertEquals(1299L, response.priceMinorSnapshot());
        assertEquals(plan.getName(), response.planName());
        assertEquals(BillingInterval.MONTH, response.billingIntervalSnapshot());
        assertEquals(1, response.billingIntervalCountSnapshot());
        assertNotNull(response.merchantTransactionId());
        assertNull(paymentRepository.findById(response.id()).orElseThrow().getActivatedSubscription());

        List<PaymentEntitlementSnapshot> snapshots =
                entitlementSnapshotRepository.findAllByPaymentTransaction_IdOrderByEntitlementKeyAsc(
                        response.id());
        assertEquals(PlanFeatureKey.values().length, snapshots.size());
        assertEquals(10L, snapshots.stream()
                .filter(snapshot -> snapshot.getEntitlementKey().equals("monthly_dm"))
                .findFirst().orElseThrow().getNumericValue());

        plan.setPriceMinor(2500L);
        plan.setCurrency("EUR");
        plan.setBillingInterval(BillingInterval.YEAR);
        plan.setBillingIntervalCount(2);
        planRepository.saveAndFlush(plan);
        PlanEntitlement dmLimit = planEntitlementRepository
                .findByPlan_IdAndEntitlementKey(plan.getId(), "monthly_dm").orElseThrow();
        dmLimit.setNumericValue(99L);
        planEntitlementRepository.saveAndFlush(dmLimit);

        PaymentTransaction reloaded = paymentRepository.findById(response.id()).orElseThrow();
        assertEquals(1299L, reloaded.getAmountMinor());
        assertEquals(1299L, reloaded.getPriceMinorSnapshot());
        assertEquals("USD", reloaded.getCurrencySnapshot());
        assertEquals(BillingInterval.MONTH, reloaded.getBillingIntervalSnapshot());
        assertEquals(1, reloaded.getBillingIntervalCountSnapshot());
        assertEquals(10L, entitlementSnapshotRepository
                .findAllByPaymentTransaction_IdOrderByEntitlementKeyAsc(response.id())
                .stream()
                .filter(snapshot -> snapshot.getEntitlementKey().equals("monthly_dm"))
                .findFirst().orElseThrow().getNumericValue());
    }

    @Test
    void rejectsDraftAndIncompletePublishedPlans() {
        SubscriptionPlan draft = createPlan(false, true);
        ResponseStatusException unpublished = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.createCheckout(user.getEmail(), new CheckoutRequest(draft.getId(), "draft-key"))
        );
        assertEquals(HttpStatus.NOT_FOUND, unpublished.getStatusCode());

        SubscriptionPlan incomplete = createPlan(true, false);
        ResponseStatusException invalid = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.createCheckout(
                        user.getEmail(),
                        new CheckoutRequest(incomplete.getId(), "incomplete-key")
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, invalid.getStatusCode());
    }

    @Test
    void returnsSameCheckoutForDuplicateIdempotencyKeyAndRejectsChangedPlan() {
        CheckoutResult first = createCheckout("stable-key");
        CheckoutResult duplicate = createCheckout("stable-key");

        assertTrue(first.created());
        assertFalse(duplicate.created());
        assertEquals(first.payment().id(), duplicate.payment().id());
        assertEquals(1, paymentRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId()).size());

        SubscriptionPlan secondPlan = createPlan(true, true);
        ResponseStatusException conflict = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.createCheckout(
                        user.getEmail(),
                        new CheckoutRequest(secondPlan.getId(), "stable-key")
                )
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    }

    @Test
    void simulatesSuccessfulPaymentIdempotentlyAndActivatesSubscription() {
        PaymentResponse checkout = createCheckout("successful-payment").payment();

        PaymentResponse first = paymentService.simulateSuccess(user.getEmail(), checkout.merchantTransactionId());
        PaymentResponse duplicate = paymentService.simulateSuccess(user.getEmail(), checkout.merchantTransactionId());

        assertEquals(PaymentStatus.SUCCEEDED, first.status());
        assertEquals(first.id(), duplicate.id());
        assertEquals(1, paymentEventRepository
                .findAllByPaymentTransaction_IdOrderByReceivedAtAsc(first.id()).size());
        List<UserSubscription> subscriptions =
                subscriptionRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId());
        assertEquals(1, subscriptions.size());
        assertEquals(
                subscriptions.get(0).getId(),
                paymentRepository.findById(first.id()).orElseThrow().getActivatedSubscription().getId()
        );
        PaymentEvent event = paymentEventRepository.findAllByPaymentTransaction_IdOrderByReceivedAtAsc(first.id())
                .get(0);
        assertEquals(PaymentEventProcessingStatus.PROCESSED, event.getProcessingStatus());
        assertEquals(PaymentEventVerificationStatus.VERIFIED, event.getVerificationStatus());

        ResponseStatusException conflict = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.simulateFailure(user.getEmail(), checkout.merchantTransactionId())
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    }

    @Test
    void simulatesFailedAndCancelledPaymentsAsTerminalStates() {
        PaymentResponse failedCheckout = createCheckout("failed-payment").payment();
        PaymentResponse failed = paymentService.simulateFailure(
                user.getEmail(),
                failedCheckout.merchantTransactionId()
        );
        assertEquals(PaymentStatus.FAILED, failed.status());

        PaymentResponse cancelledCheckout = createCheckout("cancelled-payment").payment();
        PaymentResponse cancelled = paymentService.simulateCancellation(
                user.getEmail(),
                cancelledCheckout.merchantTransactionId()
        );
        assertEquals(PaymentStatus.CANCELLED, cancelled.status());
        assertEquals(2, paymentEventRepository
                .findAllByPaymentTransaction_IdOrderByReceivedAtAsc(failed.id()).size()
                + paymentEventRepository
                .findAllByPaymentTransaction_IdOrderByReceivedAtAsc(cancelled.id()).size());
    }

    @Test
    void statusIsPrivateToOwningUserAndVerifiedFromMockGateway() {
        PaymentResponse checkout = createCheckout("private-status").payment();
        User otherUser = createUser();

        ResponseStatusException notFound = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.getPaymentStatus(otherUser.getEmail(), checkout.merchantTransactionId())
        );
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatusCode());
        assertEquals(PaymentStatus.PENDING, paymentService
                .getPaymentStatus(user.getEmail(), checkout.merchantTransactionId()).status());
    }

    @Test
    void allowsRenewalAfterExpiryAndPlanSwitchWhileBlockingSameActivePlan() {
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        UserSubscription expired = subscriptionRepository.saveAndFlush(UserSubscription.builder()
                .user(user)
                .plan(plan)
                .priceMinor(plan.getPriceMinor())
                .currency(plan.getCurrency())
                .billingInterval(plan.getBillingInterval())
                .billingIntervalCount(plan.getBillingIntervalCount())
                .status(SubscriptionStatus.EXPIRED)
                .startsAt(now.minusSeconds(120))
                .expiresAt(now.minusSeconds(60))
                .build());

        // 1. Expired subscription can be renewed
        PaymentResponse renewalCheckout = paymentService
                .createCheckout(user.getEmail(), new CheckoutRequest(plan.getId(), "renew-after-expiry"))
                .payment();
        paymentService.simulateSuccess(user.getEmail(), renewalCheckout.merchantTransactionId());
        PaymentResponse renewed = paymentService.getPaymentStatus(user.getEmail(), renewalCheckout.merchantTransactionId());
        assertEquals(PaymentStatus.SUCCEEDED, renewed.status());
        assertNotNull(renewed.activatedSubscriptionId());
        assertNotEquals(expired.getId(), renewed.activatedSubscriptionId());

        // 2. Purchasing the same active plan is blocked
        ResponseStatusException samePlanConflict = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.createCheckout(user.getEmail(), new CheckoutRequest(plan.getId(), "duplicate-active-plan"))
        );
        assertEquals(HttpStatus.CONFLICT, samePlanConflict.getStatusCode());

        // 3. Switching to a different plan while active succeeds and supersedes old active subscription
        SubscriptionPlan proPlan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("Pro Plan " + UUID.randomUUID())
                .description("Upgraded plan")
                .priceMinor(2599L)
                .currency("INR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
        for (PlanFeatureKey feature : PlanFeatureKey.values()) {
            planEntitlementRepository.saveAndFlush(PlanEntitlement.builder()
                    .plan(proPlan)
                    .entitlementKey(feature.key())
                    .entitlementType(feature.type())
                    .booleanValue(feature.type() == EntitlementType.BOOLEAN ? true : null)
                    .numericValue(feature.type() == EntitlementType.INTEGER ? 500L : null)
                    .build());
        }

        PaymentResponse switchCheckout = paymentService
                .createCheckout(user.getEmail(), new CheckoutRequest(proPlan.getId(), "switch-to-pro"))
                .payment();
        paymentService.simulateSuccess(user.getEmail(), switchCheckout.merchantTransactionId());
        PaymentResponse switched = paymentService.getPaymentStatus(user.getEmail(), switchCheckout.merchantTransactionId());
        assertEquals(PaymentStatus.SUCCEEDED, switched.status());
        assertNotNull(switched.activatedSubscriptionId());
        assertEquals(
                SubscriptionStatus.CANCELED,
                subscriptionRepository.findById(renewed.activatedSubscriptionId()).orElseThrow().getStatus()
        );
        assertEquals(
                SubscriptionStatus.ACTIVE,
                subscriptionRepository.findById(switched.activatedSubscriptionId()).orElseThrow().getStatus()
        );
    }

    @Test
    void serializesConcurrentDuplicateCheckoutsAndSimulationEvents() throws Exception {
        CheckoutRequest request = new CheckoutRequest(plan.getId(), "concurrent-key");
        List<PaymentResponse> checkouts = runConcurrent(4, () ->
                paymentService.createCheckout(user.getEmail(), request).payment());
        Long paymentId = checkouts.get(0).id();
        assertTrue(checkouts.stream().allMatch(response -> response.id().equals(paymentId)));
        assertEquals(1, paymentRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId()).size());

        String merchantId = checkouts.get(0).merchantTransactionId();
        List<PaymentResponse> results = runConcurrent(4, () ->
                paymentService.simulateSuccess(user.getEmail(), merchantId));
        assertTrue(results.stream().allMatch(response -> response.status() == PaymentStatus.SUCCEEDED));
        assertEquals(1, paymentEventRepository
                .findAllByPaymentTransaction_IdOrderByReceivedAtAsc(paymentId).size());
    }

    @Test
    void recoversAndResumesPendingCheckoutWithoutDuplicatesAndAllowsCancelToSwitchPlans() {
        CheckoutResult initial = createCheckout("abandoned-pro-key");
        assertTrue(initial.created());
        assertEquals(PaymentStatus.PENDING, initial.payment().status());

        Optional<PaymentResponse> pending = paymentService.getPendingCheckout(user.getEmail());
        assertTrue(pending.isPresent());
        assertEquals(initial.payment().merchantTransactionId(), pending.get().merchantTransactionId());

        // Resuming same plan with a different idempotency key returns the existing pending checkout
        CheckoutResult resumed = createCheckout("resumed-pro-key");
        assertFalse(resumed.created());
        assertEquals(initial.payment().id(), resumed.payment().id());
        assertEquals(1, paymentRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId()).size());

        // Selecting a different plan while Pro checkout is pending is rejected until cancelled
        SubscriptionPlan advancedPlan = createPlan(true, true);
        advancedPlan.setPriceMinor(2999L);
        planRepository.saveAndFlush(advancedPlan);
        ResponseStatusException conflict = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.createCheckout(
                        user.getEmail(),
                        new CheckoutRequest(advancedPlan.getId(), "switch-to-advanced-while-pending")
                )
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());

        // Cancelling the pending Pro checkout clears the block and allows Advanced checkout
        PaymentResponse cancelled = paymentService.cancelPendingCheckout(
                user.getEmail(),
                initial.payment().merchantTransactionId()
        );
        assertEquals(PaymentStatus.CANCELLED, cancelled.status());
        assertTrue(paymentService.getPendingCheckout(user.getEmail()).isEmpty());

        CheckoutResult advancedCheckout = paymentService.createCheckout(
                user.getEmail(),
                new CheckoutRequest(advancedPlan.getId(), "advanced-after-cancel")
        );
        assertTrue(advancedCheckout.created());
        assertEquals(PaymentStatus.PENDING, advancedCheckout.payment().status());

        // Succeeded payment cannot be cancelled
        paymentService.simulateSuccess(user.getEmail(), advancedCheckout.payment().merchantTransactionId());
        ResponseStatusException cancelSucceeded = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.cancelPendingCheckout(
                        user.getEmail(),
                        advancedCheckout.payment().merchantTransactionId()
                )
        );
        assertEquals(HttpStatus.CONFLICT, cancelSucceeded.getStatusCode());
    }

    @Test
    void failedGatewayInitiationDoesNotLeaveBlockingCreatedTransaction() {
        PaymentTransaction created = paymentRepository.saveAndFlush(PaymentTransaction.builder()
                .merchantTransactionId("tx-init-fail-" + UUID.randomUUID())
                .idempotencyKey("init-fail-key-" + UUID.randomUUID())
                .user(user)
                .plan(plan)
                .planNameSnapshot(plan.getName())
                .provider(PaymentProvider.MOCK)
                .amountMinor(plan.getPriceMinor())
                .currency(plan.getCurrency())
                .priceMinorSnapshot(plan.getPriceMinor())
                .currencySnapshot(plan.getCurrency())
                .billingIntervalSnapshot(plan.getBillingInterval())
                .billingIntervalCountSnapshot(plan.getBillingIntervalCount())
                .status(PaymentStatus.CREATED)
                .build());

        PaymentTransaction failed = persistenceService.markInitiationFailed(
                created.getId(),
                "payment.initiation_failed"
        );
        assertEquals(PaymentStatus.FAILED, failed.getStatus());
        assertNotNull(failed.getCompletedAt());

        CheckoutResult retry = createCheckout("retry-after-init-failure");
        assertTrue(retry.created());
        assertEquals(PaymentStatus.PENDING, retry.payment().status());
    }

    private CheckoutResult createCheckout(String idempotencyKey) {
        return paymentService.createCheckout(user.getEmail(), new CheckoutRequest(plan.getId(), idempotencyKey));
    }

    private User createUser() {
        User created = userRepository.saveAndFlush(User.builder()
                .email("payment-service-" + UUID.randomUUID() + "@example.com")
                .passwordHash("test-password-hash")
                .build());
        return created;
    }

    private SubscriptionPlan createPlan(boolean published, boolean completeEntitlements) {
        SubscriptionPlan created = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("payment-service-plan-" + UUID.randomUUID())
                .priceMinor(1299L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(published)
                .build());
        if (completeEntitlements) {
            List<PlanEntitlement> entitlements = java.util.Arrays.stream(PlanFeatureKey.values())
                    .map(feature -> PlanEntitlement.builder()
                            .plan(created)
                            .entitlementKey(feature.key())
                            .entitlementType(feature.type())
                            .booleanValue(feature.type() == EntitlementType.BOOLEAN ? Boolean.FALSE : null)
                            .numericValue(feature.type() == EntitlementType.INTEGER ? 10L : null)
                            .build())
                    .toList();
            planEntitlementRepository.saveAllAndFlush(entitlements);
        }
        return created;
    }

    private List<PaymentResponse> runConcurrent(int count, java.util.concurrent.Callable<PaymentResponse> action)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PaymentResponse>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(10, TimeUnit.SECONDS));
                    return action.call();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<PaymentResponse> results = new ArrayList<>();
            for (Future<PaymentResponse> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void succeededPaymentGeneratesPermanentUniqueReceiptAndImmutableBillingDetails() {
        User user = createUser();
        String originalEmail = user.getEmail();
        SubscriptionPlan plan = createPlan(true, true);

        PaymentResponse pending = paymentService.createCheckout(
                originalEmail,
                new CheckoutRequest(plan.getId(), "receipt-idem-1")
        ).payment();
        assertNull(pending.receiptNumber());
        assertEquals(originalEmail, pending.billedToEmail());

        PaymentResponse succeeded = paymentService.simulateSuccess(originalEmail, pending.merchantTransactionId());
        assertEquals(PaymentStatus.SUCCEEDED, succeeded.status());
        assertNotNull(succeeded.receiptNumber());
        assertTrue(succeeded.receiptNumber().startsWith("INF-REC-"));
        assertEquals(originalEmail, succeeded.billedToEmail());
        assertNotNull(succeeded.activatedSubscriptionId());
        assertNotNull(succeeded.billingPeriodStart());
        assertNotNull(succeeded.billingPeriodEnd());

        // Mutating the user's email later must not alter historical billing details on the receipt
        String updatedEmail = "payment-service-updated-" + UUID.randomUUID() + "@example.com";
        user.setEmail(updatedEmail);
        userRepository.saveAndFlush(user);

        PaymentResponse fetched = paymentService.getPaymentStatus(updatedEmail, pending.merchantTransactionId());
        assertEquals(succeeded.receiptNumber(), fetched.receiptNumber());
        assertEquals(originalEmail, fetched.billedToEmail());
        assertEquals(succeeded.billingPeriodStart(), fetched.billingPeriodStart());
        assertEquals(succeeded.billingPeriodEnd(), fetched.billingPeriodEnd());

        // Failed payment must not receive a receipt number
        User failedUser = createUser();
        PaymentResponse failedCheckout = paymentService.createCheckout(
                failedUser.getEmail(),
                new CheckoutRequest(plan.getId(), "receipt-idem-fail")
        ).payment();
        PaymentResponse failed = paymentService.simulateFailure(failedUser.getEmail(), failedCheckout.merchantTransactionId());
        assertEquals(PaymentStatus.FAILED, failed.status());
        assertNull(failed.receiptNumber());
    }

    @Test
    void paymentHistoryIsPaginatedAndEnforcesOwnership() {
        User owner = createUser();
        User otherUser = createUser();
        SubscriptionPlan plan = createPlan(true, true);

        PaymentResponse first = paymentService.createCheckout(
                owner.getEmail(),
                new CheckoutRequest(plan.getId(), "hist-1")
        ).payment();
        paymentService.simulateFailure(owner.getEmail(), first.merchantTransactionId());

        PaymentResponse second = paymentService.createCheckout(
                owner.getEmail(),
                new CheckoutRequest(plan.getId(), "hist-2")
        ).payment();
        paymentService.simulateSuccess(owner.getEmail(), second.merchantTransactionId());

        PaymentResponse otherPayment = paymentService.createCheckout(
                otherUser.getEmail(),
                new CheckoutRequest(plan.getId(), "hist-other")
        ).payment();
        paymentService.simulateSuccess(otherUser.getEmail(), otherPayment.merchantTransactionId());

        var pageZero = paymentService.getPaymentHistory(owner.getEmail(), 0, 1);
        assertEquals(1, pageZero.content().size());
        assertEquals(2, pageZero.totalElements());
        assertEquals(2, pageZero.totalPages());
        assertTrue(pageZero.first());
        assertFalse(pageZero.last());
        assertEquals(second.merchantTransactionId(), pageZero.content().get(0).merchantTransactionId());
        assertNotNull(pageZero.content().get(0).receiptNumber());

        var pageOne = paymentService.getPaymentHistory(owner.getEmail(), 1, 1);
        assertEquals(1, pageOne.content().size());
        assertEquals(first.merchantTransactionId(), pageOne.content().get(0).merchantTransactionId());
        assertNull(pageOne.content().get(0).receiptNumber());

        ResponseStatusException unauthorizedLookup = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.getPaymentStatus(otherUser.getEmail(), second.merchantTransactionId())
        );
        assertEquals(HttpStatus.NOT_FOUND, unauthorizedLookup.getStatusCode());
    }
}
