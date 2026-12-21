package com.autodm.service;

import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.SubscriptionStatus;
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
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(SubscriptionServiceIntegrationTest.TestClockConfiguration.class)
class SubscriptionServiceIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-31T12:00:00Z");

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    private Long userId;
    private Long planId;
    private boolean safeDatabase;

    @BeforeEach
    void setUp() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Subscription service tests must run only on auto_dm_test or auto_dm_test_isolated");
            safeDatabase = true;
        }

        User user = userRepository.saveAndFlush(User.builder()
                .email("subscription-service-" + UUID.randomUUID() + "@example.com")
                .passwordHash("test-password-hash")
                .build());
        userId = user.getId();

        SubscriptionPlan plan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("service-test-" + UUID.randomUUID())
                .priceMinor(1299L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
        planId = plan.getId();
    }

    @AfterEach
    void cleanUp() {
        if (!safeDatabase) {
            return;
        }
        if (userId != null) {
            jdbcTemplate.update("DELETE FROM user_subscriptions WHERE user_id = ?", userId);
        }
        if (planId != null) {
            jdbcTemplate.update("DELETE FROM plan_entitlements WHERE plan_id = ?", planId);
            jdbcTemplate.update("DELETE FROM subscription_plans WHERE id = ?", planId);
        }
        if (userId != null) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    @Test
    void shouldAssignPublishedPlanAndPreservePriceSnapshot() {
        UserSubscription assigned = subscriptionService.assignPublishedPlan(userId, planId);

        assertEquals(NOW, assigned.getStartsAt());
        assertEquals(Instant.parse("2026-02-28T12:00:00Z"), assigned.getExpiresAt());
        assertEquals(SubscriptionStatus.ACTIVE, assigned.getStatus());
        assertEquals(1299L, assigned.getPriceMinor());
        assertEquals("EUR", assigned.getCurrency());
        assertTrue(subscriptionService.getCurrentActiveSubscription(userId).isPresent());

        SubscriptionPlan plan = planRepository.findById(planId).orElseThrow();
        plan.setPriceMinor(2500L);
        plan.setCurrency("USD");
        planRepository.saveAndFlush(plan);

        UserSubscription reloaded = subscriptionRepository.findById(assigned.getId()).orElseThrow();
        assertEquals(1299L, reloaded.getPriceMinor());
        assertEquals("EUR", reloaded.getCurrency());
    }

    @Test
    void shouldExpireAtTheBoundaryAndRemainIdempotent() {
        User user = userRepository.findById(userId).orElseThrow();
        SubscriptionPlan plan = planRepository.findById(planId).orElseThrow();
        subscriptionRepository.saveAndFlush(UserSubscription.builder()
                .user(user)
                .plan(plan)
                .priceMinor(1299L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(NOW.minusSeconds(60))
                .expiresAt(NOW)
                .build());

        assertTrue(subscriptionService.getCurrentActiveSubscription(userId).isEmpty());
        assertEquals(1, subscriptionService.expireSubscriptions());
        assertEquals(0, subscriptionService.expireSubscriptions());
        assertTrue(subscriptionService.getCurrentActiveSubscription(userId).isEmpty());
    }

    @Test
    void shouldSerializeConcurrentAssignmentsForTheSameUser() throws Exception {
        int workerCount = 4;
        ExecutorService executor = Executors.newFixedThreadPool(workerCount);
        CountDownLatch ready = new CountDownLatch(workerCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();

        try {
            for (int i = 0; i < workerCount; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    try {
                        subscriptionService.assignPublishedPlan(userId, planId);
                        return true;
                    } catch (ResponseStatusException exception) {
                        if (exception.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                            return false;
                        }
                        throw exception;
                    }
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            int successfulAssignments = 0;
            for (Future<Boolean> result : results) {
                if (result.get(15, TimeUnit.SECONDS)) {
                    successfulAssignments++;
                }
            }

            assertEquals(1, successfulAssignments);
            assertEquals(1, subscriptionRepository.findAllByUser_IdOrderByCreatedAtDesc(userId).size());
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfiguration {

        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Test
    void scheduledWorkerExpiresDuePlanWhileWebInstanceLeavesItAlone() {
        var subscription = subscriptionRepository.saveAndFlush(UserSubscription.builder()
                .user(userRepository.findById(userId).orElseThrow())
                .plan(planRepository.findById(planId).orElseThrow())
                .priceMinor(1299L).currency("EUR").billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1).status(SubscriptionStatus.ACTIVE)
                .startsAt(NOW.minusSeconds(60)).expiresAt(NOW).build());
        var job = new SubscriptionExpiryJob(subscriptionService);
        org.springframework.test.util.ReflectionTestUtils.setField(job, "role", "web");
        job.expireDueSubscriptions();
        assertEquals(SubscriptionStatus.ACTIVE, subscriptionRepository.findById(subscription.getId()).orElseThrow().getStatus());
        org.springframework.test.util.ReflectionTestUtils.setField(job, "role", "worker");
        job.expireDueSubscriptions();
        job.expireDueSubscriptions();
        assertEquals(SubscriptionStatus.EXPIRED, subscriptionRepository.findById(subscription.getId()).orElseThrow().getStatus());
    }
}
