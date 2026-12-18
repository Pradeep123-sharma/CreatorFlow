package com.autodm.repository;

import com.autodm.entity.*;
import com.autodm.enums.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PaymentPersistenceIntegrationTest {

    @Autowired
    private PaymentTransactionRepository paymentTransactionRepository;

    @Autowired
    private PaymentEntitlementSnapshotRepository entitlementSnapshotRepository;

    @Autowired
    private PaymentEventRepository paymentEventRepository;

    @Autowired
    private UserSubscriptionRepository userSubscriptionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void verifyTestDatabase() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Payment persistence tests must run only on auto_dm_test or auto_dm_test_isolated");
        }
    }

    @Test
    void persistsPaymentSnapshotsEventsAndLazyRelationships() {
        TestData data = createPayment("persist");
        PaymentEvent event = paymentEventRepository.saveAndFlush(PaymentEvent.builder()
                .paymentTransaction(data.payment())
                .provider(PaymentProvider.MOCK)
                .providerEventId("evt-" + UUID.randomUUID())
                .eventType("payment.pending")
                .build());

        entityManager.clear();

        PaymentTransaction payment = paymentTransactionRepository
                .findByMerchantTransactionId(data.payment().getMerchantTransactionId())
                .orElseThrow();
        assertEquals(PaymentStatus.CREATED, payment.getStatus());
        assertEquals(1299L, payment.getAmountMinor());
        assertEquals(1299L, payment.getPriceMinorSnapshot());
        assertEquals("USD", payment.getCurrencySnapshot());
        assertEquals(BillingInterval.MONTH, payment.getBillingIntervalSnapshot());
        assertEquals(1, payment.getBillingIntervalCountSnapshot());
        assertFalse(entityManagerFactory.getPersistenceUnitUtil().isLoaded(payment, "user"));
        assertFalse(entityManagerFactory.getPersistenceUnitUtil().isLoaded(payment, "plan"));
        assertEquals(data.user().getId(), payment.getUser().getId());
        assertEquals(data.plan().getId(), payment.getPlan().getId());

        entityManager.clear();
        List<PaymentEntitlementSnapshot> snapshots =
                entitlementSnapshotRepository.findAllByPaymentTransaction_IdOrderByEntitlementKeyAsc(
                        payment.getId());
        assertEquals(1, snapshots.size());
        assertEquals("monthly_dm", snapshots.get(0).getEntitlementKey());
        assertEquals(50L, snapshots.get(0).getNumericValue());
        assertFalse(entityManagerFactory.getPersistenceUnitUtil()
                .isLoaded(snapshots.get(0), "paymentTransaction"));

        assertEquals(event.getId(), paymentEventRepository
                .findByProviderAndProviderEventId(event.getProvider(), event.getProviderEventId())
                .orElseThrow().getId());
        assertNull(payment.getActivatedSubscription());
        assertEquals(List.of(event.getId()), paymentEventRepository
                .findAllByPaymentTransaction_IdOrderByReceivedAtAsc(payment.getId())
                .stream().map(PaymentEvent::getId).toList());
        assertEquals(List.of(PaymentStatus.CREATED), paymentTransactionRepository
                .findAllByUser_IdOrderByCreatedAtDesc(data.user().getId())
                .stream().map(PaymentTransaction::getStatus).toList());
    }

    @Test
    void rejectsNegativeAmountsAndUnsupportedPaymentStates() {
        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "INSERT INTO payment_transactions " +
                        "(merchant_transaction_id, idempotency_key, user_id, plan_id, plan_name_snapshot, " +
                        "provider, amount_minor, currency, price_minor_snapshot, currency_snapshot, " +
                        "billing_interval_snapshot, billing_interval_count_snapshot, status) " +
                        "VALUES (?, ?, ?, ?, ?, 'MOCK', -1, 'USD', 1299, 'USD', 'MONTH', 1, 'CREATED')",
                "invalid-amount-" + UUID.randomUUID(),
                "idem-" + UUID.randomUUID(),
                ensureUser().getId(),
                ensurePlan().getId(),
                "snapshot plan"));

        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "INSERT INTO payment_transactions " +
                        "(merchant_transaction_id, idempotency_key, user_id, plan_id, plan_name_snapshot, " +
                        "provider, amount_minor, currency, price_minor_snapshot, currency_snapshot, " +
                        "billing_interval_snapshot, billing_interval_count_snapshot, status) " +
                        "VALUES (?, ?, ?, ?, ?, 'OTHER', 1299, 'USD', 1299, 'USD', 'MONTH', 1, 'CREATED')",
                "invalid-provider-" + UUID.randomUUID(),
                "idem-" + UUID.randomUUID(),
                ensureUser().getId(),
                ensurePlan().getId(),
                "snapshot plan"));

        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "INSERT INTO payment_transactions " +
                        "(merchant_transaction_id, idempotency_key, user_id, plan_id, plan_name_snapshot, " +
                        "provider, amount_minor, currency, price_minor_snapshot, currency_snapshot, " +
                        "billing_interval_snapshot, billing_interval_count_snapshot, status) " +
                        "VALUES (?, ?, ?, ?, ?, 'MOCK', 1299, 'USD', 1299, 'USD', 'MONTH', 1, 'REFUNDED')",
                "invalid-status-" + UUID.randomUUID(),
                "idem-" + UUID.randomUUID(),
                ensureUser().getId(),
                ensurePlan().getId(),
                "snapshot plan"));
    }

    @Test
    void rejectsDuplicateMerchantTransactionId() {
        TestData first = createPayment("merchant-duplicate");
        paymentTransactionRepository.saveAndFlush(first.payment());
        PaymentTransaction duplicate = createTransaction(
                first.user(), first.plan(), first.payment().getMerchantTransactionId(),
                "different-idempotency-" + UUID.randomUUID());

        assertThrows(DataAccessException.class, () -> paymentTransactionRepository.saveAndFlush(duplicate));
    }

    @Test
    void rejectsDuplicateUserScopedIdempotencyKey() {
        TestData first = createPayment("idempotency-duplicate");
        PaymentTransaction duplicate = createTransaction(
                first.user(), first.plan(),
                "different-merchant-" + UUID.randomUUID(),
                first.payment().getIdempotencyKey());

        assertThrows(DataAccessException.class, () -> paymentTransactionRepository.saveAndFlush(duplicate));
    }

    @Test
    void rejectsDuplicatePaymentEventsForSameProvider() {
        TestData data = createPayment("event-duplicate");
        paymentTransactionRepository.saveAndFlush(data.payment());
        String providerEventId = "evt-" + UUID.randomUUID();
        paymentEventRepository.saveAndFlush(PaymentEvent.builder()
                .paymentTransaction(data.payment())
                .provider(PaymentProvider.MOCK)
                .providerEventId(providerEventId)
                .eventType("payment.pending")
                .build());

        assertThrows(DataAccessException.class, () -> paymentEventRepository.saveAndFlush(
                PaymentEvent.builder()
                        .paymentTransaction(data.payment())
                        .provider(PaymentProvider.MOCK)
                        .providerEventId(providerEventId)
                        .eventType("payment.pending")
                        .build()));
    }

    @Test
    void planChangesDoNotAlterPurchasedPriceOrEntitlementSnapshots() {
        TestData data = createPayment("snapshot-preservation");
        String originalPlanName = data.plan().getName();
        PlanEntitlement planEntitlement = PlanEntitlement.builder()
                .plan(data.plan())
                .entitlementKey("monthly_dm")
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(50L)
                .build();
        entityManager.persist(planEntitlement);
        entityManager.flush();
        PaymentEntitlementSnapshot snapshot = data.snapshot();

        data.plan().setPriceMinor(2500L);
        data.plan().setCurrency("EUR");
        data.plan().setName("changed-" + UUID.randomUUID());
        data.plan().setBillingInterval(BillingInterval.YEAR);
        data.plan().setBillingIntervalCount(2);
        planEntitlement.setNumericValue(100L);
        planRepository.saveAndFlush(data.plan());
        entityManager.flush();
        entityManager.clear();

        PaymentTransaction payment = paymentTransactionRepository.findById(data.payment().getId())
                .orElseThrow();
        PaymentEntitlementSnapshot reloadedSnapshot =
                entitlementSnapshotRepository.findById(snapshot.getId()).orElseThrow();
        assertEquals(1299L, payment.getAmountMinor());
        assertEquals(1299L, payment.getPriceMinorSnapshot());
        assertEquals(originalPlanName, payment.getPlanNameSnapshot());
        assertEquals("USD", payment.getCurrencySnapshot());
        assertEquals(BillingInterval.MONTH, payment.getBillingIntervalSnapshot());
        assertEquals(1, payment.getBillingIntervalCountSnapshot());
        assertEquals(50L, reloadedSnapshot.getNumericValue());
        assertEquals(2500L, payment.getPlan().getPriceMinor());
    }

    @Test
    void findsPaymentByUserScopedIdempotencyKeyAndPendingVerifiedEvents() {
        TestData data = createPayment("idempotency-query");
        String providerReference = "provider-ref-" + UUID.randomUUID();
        data.payment().setProviderTransactionReference(providerReference);
        paymentTransactionRepository.saveAndFlush(data.payment());
        PaymentEvent event = paymentEventRepository.saveAndFlush(PaymentEvent.builder()
                .paymentTransaction(data.payment())
                .provider(PaymentProvider.MOCK)
                .providerEventId("evt-" + UUID.randomUUID())
                .eventType("payment.succeeded")
                .processingStatus(PaymentEventProcessingStatus.RECEIVED)
                .verificationStatus(PaymentEventVerificationStatus.VERIFIED)
                .verifiedAt(Instant.now())
                .build());

        assertEquals(data.payment().getId(), paymentTransactionRepository
                .findByUser_IdAndIdempotencyKey(data.user().getId(), data.payment().getIdempotencyKey())
                .orElseThrow().getId());
        assertEquals(data.payment().getId(), paymentTransactionRepository
                .findByProviderAndProviderTransactionReference(PaymentProvider.MOCK, providerReference)
                .orElseThrow().getId());
        assertEquals(List.of(event.getId()), paymentEventRepository
                .findAllByProcessingStatusAndVerificationStatusOrderByReceivedAtAsc(
                        PaymentEventProcessingStatus.RECEIVED,
                        PaymentEventVerificationStatus.VERIFIED)
                .stream().map(PaymentEvent::getId).toList());
    }

    @Test
    void storesOptionalActivatedSubscriptionReference() {
        TestData data = createPayment("activated-subscription");
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        UserSubscription subscription = userSubscriptionRepository.saveAndFlush(UserSubscription.builder()
                .user(data.user())
                .plan(data.plan())
                .priceMinor(data.payment().getPriceMinorSnapshot())
                .currency(data.payment().getCurrencySnapshot())
                .billingInterval(data.payment().getBillingIntervalSnapshot())
                .billingIntervalCount(data.payment().getBillingIntervalCountSnapshot())
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(now)
                .expiresAt(now.plusSeconds(30L * 24 * 60 * 60))
                .build());

        data.payment().setActivatedSubscription(subscription);
        data.payment().setStatus(PaymentStatus.SUCCEEDED);
        data.payment().setCompletedAt(now);
        paymentTransactionRepository.saveAndFlush(data.payment());
        entityManager.clear();

        PaymentTransaction reloaded = paymentTransactionRepository.findById(data.payment().getId())
                .orElseThrow();
        assertEquals(PaymentStatus.SUCCEEDED, reloaded.getStatus());
        assertEquals(now, reloaded.getCompletedAt());
        assertFalse(entityManagerFactory.getPersistenceUnitUtil()
                .isLoaded(reloaded, "activatedSubscription"));
        assertEquals(subscription.getId(), reloaded.getActivatedSubscription().getId());
    }

    private TestData createPayment(String suffix) {
        User user = ensureUser();
        SubscriptionPlan plan = ensurePlan();
        PaymentTransaction payment = createTransaction(
                user,
                plan,
                "merchant-" + suffix + "-" + UUID.randomUUID(),
                "idem-" + suffix + "-" + UUID.randomUUID());
        paymentTransactionRepository.saveAndFlush(payment);
        PaymentEntitlementSnapshot snapshot = entitlementSnapshotRepository.saveAndFlush(
                PaymentEntitlementSnapshot.builder()
                        .paymentTransaction(payment)
                        .entitlementKey("monthly_dm")
                        .entitlementType(EntitlementType.INTEGER)
                        .numericValue(50L)
                        .build());
        return new TestData(user, plan, payment, snapshot);
    }

    private PaymentTransaction createTransaction(
            User user,
            SubscriptionPlan plan,
            String merchantTransactionId,
            String idempotencyKey
    ) {
        return PaymentTransaction.builder()
                .merchantTransactionId(merchantTransactionId)
                .idempotencyKey(idempotencyKey)
                .user(user)
                .plan(plan)
                .planNameSnapshot(plan.getName())
                .provider(PaymentProvider.MOCK)
                .amountMinor(1299L)
                .currency("USD")
                .priceMinorSnapshot(1299L)
                .currencySnapshot("USD")
                .billingIntervalSnapshot(BillingInterval.MONTH)
                .billingIntervalCountSnapshot(1)
                .status(PaymentStatus.CREATED)
                .build();
    }

    private User ensureUser() {
        return userRepository.saveAndFlush(User.builder()
                .email("payment-" + UUID.randomUUID() + "@example.com")
                .passwordHash("test-password-hash")
                .build());
    }

    private SubscriptionPlan ensurePlan() {
        return planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("payment-plan-" + UUID.randomUUID())
                .priceMinor(1299L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
    }

    private record TestData(
            User user,
            SubscriptionPlan plan,
            PaymentTransaction payment,
            PaymentEntitlementSnapshot snapshot
    ) {
    }
}
