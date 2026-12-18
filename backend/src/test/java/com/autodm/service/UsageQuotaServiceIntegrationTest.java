package com.autodm.service;

import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.QuotaReservationOutcome;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(UsageQuotaServiceIntegrationTest.TestClockConfiguration.class)
class UsageQuotaServiceIntegrationTest {

    private static final Instant START =
            Instant.parse("2026-12-31T18:29:59Z");
    private static final String LIMIT_KEY = "monthly_dm";
    private static final AtomicLong ID_SEQUENCE = new AtomicLong(9_000_000L);

    @Autowired
    private UsageQuotaService quotaService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private PlanEntitlementRepository entitlementRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MutableTestClock testClock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long userId;
    private Long planId;
    private boolean safeDatabase;

    @BeforeEach
    void setUp() throws SQLException {
        testClock.setInstant(START);
        try (var connection = dataSource.getConnection()) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Usage quota tests must run only on auto_dm_test or auto_dm_test_isolated");
            safeDatabase = true;
        }

        User user = userRepository.saveAndFlush(User.builder()
                .email("quota-test-" + UUID.randomUUID() + "@example.com")
                .passwordHash("test-password-hash")
                .build());
        userId = user.getId();

        SubscriptionPlan plan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("quota-test-" + UUID.randomUUID())
                .priceMinor(1299L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
        planId = plan.getId();

        entitlementRepository.saveAndFlush(PlanEntitlement.builder()
                .plan(plan)
                .entitlementKey(LIMIT_KEY)
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(1L)
                .build());

        subscriptionRepository.saveAndFlush(UserSubscription.builder()
                .user(user)
                .plan(plan)
                .priceMinor(1299L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(START.minusSeconds(86_400))
                .expiresAt(START.plusSeconds(31_536_000))
                .build());
    }

    @AfterEach
    void cleanUp() {
        if (!safeDatabase) {
            return;
        }
        if (userId != null) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        if (planId != null) {
            jdbcTemplate.update("DELETE FROM plan_entitlements WHERE plan_id = ?", planId);
            jdbcTemplate.update("DELETE FROM subscription_plans WHERE id = ?", planId);
        }
    }

    @Test
    void shouldReserveAtomicallyAndCommitOnceAfterDeliveryRetry() {
        long eventId = nextId();
        long firstDeliveryId = nextId();
        long retriedDeliveryId = nextId();

        assertEquals(QuotaReservationOutcome.RESERVED,
                quotaService.reserve(userId, eventId, firstDeliveryId, LIMIT_KEY));
        assertEquals(QuotaReservationOutcome.ALREADY_RESERVED,
                quotaService.reserve(userId, eventId, retriedDeliveryId, LIMIT_KEY));

        QuotaSnapshot afterRetry = quotaSnapshot();
        assertEquals(1L, afterRetry.reserved());
        assertEquals(0L, afterRetry.used());
        assertEquals(0L, afterRetry.remaining());

        assertEquals(QuotaReservationOutcome.COMMITTED,
                quotaService.commitForDelivery(retriedDeliveryId));
        assertEquals(QuotaReservationOutcome.ALREADY_COMMITTED,
                quotaService.commitForDelivery(retriedDeliveryId));

        QuotaSnapshot afterCommit = quotaSnapshot();
        assertEquals(1L, afterCommit.used());
        assertEquals(0L, afterCommit.reserved());
        assertEquals(0L, afterCommit.remaining());
    }

    @Test
    void shouldRejectReservationsWhenTheQuotaIsExhausted() {
        assertEquals(QuotaReservationOutcome.RESERVED,
                quotaService.reserve(userId, nextId(), nextId(), LIMIT_KEY));
        assertEquals(QuotaReservationOutcome.QUOTA_EXHAUSTED,
                quotaService.reserve(userId, nextId(), nextId(), LIMIT_KEY));
        assertEquals(1L, quotaSnapshot().reserved());
    }

    @Test
    void shouldKeepUnknownUsageReservedUntilAnExplicitReconciliation() {
        long eventId = nextId();
        long deliveryId = nextId();
        assertEquals(QuotaReservationOutcome.RESERVED,
                quotaService.reserve(userId, eventId, deliveryId, LIMIT_KEY));

        assertEquals(QuotaReservationOutcome.UNKNOWN,
                quotaService.markUnknownForDelivery(deliveryId));
        assertEquals(1L, quotaSnapshot().reserved());
        assertEquals(0L, quotaSnapshot().used());

        assertEquals(QuotaReservationOutcome.RELEASED,
                quotaService.releaseForWebhookEvent(eventId));
        assertEquals(QuotaReservationOutcome.ALREADY_RELEASED,
                quotaService.releaseForWebhookEvent(eventId));
        assertEquals(0L, quotaSnapshot().reserved());
    }

    @Test
    void shouldNotExceedQuotaUnderConcurrentReservations() throws Exception {
        int workerCount = 2;
        ExecutorService executor = Executors.newFixedThreadPool(workerCount);
        CountDownLatch ready = new CountDownLatch(workerCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<QuotaReservationOutcome>> results = new ArrayList<>();

        try {
            for (int i = 0; i < workerCount; i++) {
                long eventId = nextId();
                long deliveryId = nextId();
                results.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    return quotaService.reserve(userId, eventId, deliveryId, LIMIT_KEY);
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            List<QuotaReservationOutcome> outcomes = new ArrayList<>();
            for (Future<QuotaReservationOutcome> result : results) {
                outcomes.add(result.get(15, TimeUnit.SECONDS));
            }

            assertEquals(1, outcomes.stream().filter(result -> result == QuotaReservationOutcome.RESERVED).count());
            assertEquals(1, outcomes.stream().filter(result -> result == QuotaReservationOutcome.QUOTA_EXHAUSTED).count());
            assertEquals(1L, quotaSnapshot().reserved());
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void shouldRollbackReservationAndCounterTogether() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        long eventId = nextId();
        long deliveryId = nextId();

        assertThrows(RollbackMarker.class, () -> transaction.executeWithoutResult(status -> {
            assertEquals(QuotaReservationOutcome.RESERVED,
                    quotaService.reserve(userId, eventId, deliveryId, LIMIT_KEY));
            throw new RollbackMarker();
        }));

        assertEquals(0L, quotaSnapshot().reserved());
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM delivery_quota_reservations WHERE webhook_event_id = ?",
                Long.class,
                eventId
        ));
    }

    @Test
    void shouldPreserveUserQuotaAfterInstagramDisconnectAndReconnect() {
        long eventId = nextId();
        long deliveryId = nextId();
        assertEquals(QuotaReservationOutcome.RESERVED,
                quotaService.reserve(userId, eventId, deliveryId, LIMIT_KEY));
        assertEquals(QuotaReservationOutcome.COMMITTED,
                quotaService.commitForDelivery(deliveryId));

        Long oldAccountId = insertInstagramAccount("17841400000000001");
        jdbcTemplate.update("DELETE FROM instagram_accounts WHERE id = ?", oldAccountId);
        insertInstagramAccount("17841400000000002");

        assertEquals(1L, quotaSnapshot().used());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT used_count FROM monthly_user_dm_usage WHERE user_id = ? AND usage_month = ?",
                Long.class,
                userId,
                "2026-12"
        ));
    }

    @Test
    void shouldUseAsiaKolkataMonthBoundaryForCountersAndReservations() {
        long decemberEventId = nextId();
        long decemberDeliveryId = nextId();
        assertEquals(QuotaReservationOutcome.RESERVED,
                quotaService.reserve(userId, decemberEventId, decemberDeliveryId, LIMIT_KEY));
        assertEquals("2026-12", quotaSnapshot().usageMonth());

        testClock.setInstant(Instant.parse("2026-12-31T18:30:00Z"));
        long januaryEventId = nextId();
        long januaryDeliveryId = nextId();
        assertEquals(QuotaReservationOutcome.RESERVED,
                quotaService.reserve(userId, januaryEventId, januaryDeliveryId, LIMIT_KEY));

        QuotaSnapshot january = quotaSnapshot();
        assertEquals("2027-01", january.usageMonth());
        assertEquals(0L, january.used());
        assertEquals(1L, january.reserved());

        assertEquals(QuotaReservationOutcome.COMMITTED,
                quotaService.commitForWebhookEvent(decemberEventId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT used_count FROM monthly_user_dm_usage WHERE user_id = ? AND usage_month = ?",
                Long.class,
                userId,
                "2026-12"
        ));
    }

    private QuotaSnapshot quotaSnapshot() {
        return quotaService.getUsage(userId, LIMIT_KEY).value().orElseThrow();
    }

    private Long insertInstagramAccount(String igUserId) {
        jdbcTemplate.update(
                """
                INSERT INTO instagram_accounts
                    (user_id, ig_user_id, username, encrypted_access_token)
                VALUES (?, ?, ?, ?)
                """,
                userId,
                igUserId,
                "quota_test",
                "encrypted-test-token"
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM instagram_accounts WHERE ig_user_id = ?",
                Long.class,
                igUserId
        );
    }

    private long nextId() {
        return ID_SEQUENCE.incrementAndGet();
    }

    private static class RollbackMarker extends RuntimeException {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfiguration {

        @Bean
        @Primary
        MutableTestClock usageQuotaClock() {
            return new MutableTestClock(START, ZoneOffset.UTC);
        }
    }

    static class MutableTestClock extends Clock {

        private final AtomicReference<Instant> instant;
        private final ZoneId zone;

        MutableTestClock(Instant instant, ZoneId zone) {
            this(new AtomicReference<>(instant), zone);
        }

        private MutableTestClock(AtomicReference<Instant> instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void setInstant(Instant value) {
            instant.set(value);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableTestClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant.get();
        }
    }
}
