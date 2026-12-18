package com.autodm.service;

import com.autodm.TestDatabaseGuard;
import com.autodm.dto.CurrentSubscriptionResponse;
import com.autodm.dto.PlanMetadataRequest;
import com.autodm.dto.RegisterRequest;
import com.autodm.dto.SubscriptionPlanResponse;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserRole;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.SubscriptionStatus;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

@SpringBootTest
@ActiveProfiles("test")
class DefaultFreeSubscriptionIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private SubscriptionReadService subscriptionReadService;

    @Autowired
    private PlanManagementService planManagementService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private PlanEntitlementRepository entitlementRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private PaymentTransactionRepository paymentRepository;

    @Autowired
    private Clock clock;

    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdPlanIds = new ArrayList<>();
    private Long adminUserId;
    private String adminEmail;
    private Long defaultFreePlanId;

    @BeforeEach
    void setUp() throws SQLException {
        TestDatabaseGuard.assertTestDatabase(dataSource);
        jdbcTemplate.update("UPDATE subscription_plans SET is_default = FALSE WHERE is_default = TRUE");

        adminEmail = "plan-admin-" + UUID.randomUUID() + "@example.com";
        User admin = userRepository.saveAndFlush(User.builder()
                .email(adminEmail)
                .passwordHash("hash")
                .emailVerified(true)
                .role(UserRole.ADMIN)
                .build());
        adminUserId = admin.getId();
        createdUserIds.add(adminUserId);

        SubscriptionPlan freePlan = createFreePlan("free-default-" + UUID.randomUUID(), true);
        defaultFreePlanId = freePlan.getId();
        planManagementService.setDefaultPlan(defaultFreePlanId, adminEmail);
    }

    @AfterEach
    void tearDown() {
        for (Long userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM monthly_user_dm_usage WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM user_subscriptions WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM auth_action_tokens WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM admin_audit_logs WHERE admin_user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        jdbcTemplate.update("UPDATE subscription_plans SET is_default = FALSE WHERE is_default = TRUE");
        for (Long planId : createdPlanIds) {
            jdbcTemplate.update("DELETE FROM plan_entitlements WHERE plan_id = ?", planId);
            jdbcTemplate.update("DELETE FROM subscription_plans WHERE id = ?", planId);
        }
        createdUserIds.clear();
        createdPlanIds.clear();
    }

    private SubscriptionPlan createFreePlan(String name, boolean published) {
        SubscriptionPlan plan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name(name)
                .priceMinor(0L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(published)
                .build());
        createdPlanIds.add(plan.getId());
        for (PlanFeatureKey key : PlanFeatureKey.values()) {
            entitlementRepository.saveAndFlush(PlanEntitlement.builder()
                    .plan(plan)
                    .entitlementKey(key.key())
                    .entitlementType(key.type())
                    .booleanValue(key.type() == EntitlementType.BOOLEAN ? Boolean.FALSE : null)
                    .numericValue(key.type() == EntitlementType.INTEGER ? 10L : null)
                    .build());
        }
        return plan;
    }

    @Test
    void shouldAssignDefaultFreePlanToNewUsersWithoutPaymentTransaction() {
        String email = "new-free-" + UUID.randomUUID() + "@example.com";
        authService.register(new RegisterRequest(email, "StrongPassword123!"), "http://localhost:5173");
        User user = userRepository.findByEmail(email).orElseThrow();
        createdUserIds.add(user.getId());

        Optional<UserSubscription> assigned = subscriptionService.ensureDefaultFreeSubscriptionIfEligible(user.getId());
        assertTrue(assigned.isPresent());
        assertEquals(defaultFreePlanId, assigned.get().getPlan().getId());
        assertEquals(0L, assigned.get().getPriceMinor());
        assertEquals(SubscriptionStatus.ACTIVE, assigned.get().getStatus());
        assertTrue(paymentRepository.findAll().stream().noneMatch(p -> p.getUser().getId().equals(user.getId())));
    }

    @Test
    void shouldHandleMissingDefaultPlanSafely() {
        jdbcTemplate.update("UPDATE subscription_plans SET is_default = FALSE WHERE is_default = TRUE");

        User regularUser = userRepository.saveAndFlush(User.builder()
                .email("no-default-" + UUID.randomUUID() + "@example.com")
                .passwordHash("hash")
                .emailVerified(true)
                .role(UserRole.USER)
                .build());
        createdUserIds.add(regularUser.getId());

        CurrentSubscriptionResponse response = subscriptionReadService.getCurrentSubscription(regularUser.getEmail());
        assertEquals("NO_ACTIVE_SUBSCRIPTION", response.status());
        assertNull(response.subscription());
    }

    @Test
    void shouldRejectPaidOrUnpublishedPlansAsDefaultAndProtectActiveDefaultPlan() {
        SubscriptionPlan unpublishedFree = createFreePlan("unpublished-free-" + UUID.randomUUID(), false);
        assertThrows(
                ResponseStatusException.class,
                () -> planManagementService.setDefaultPlan(unpublishedFree.getId(), adminEmail)
        );

        SubscriptionPlan paidPlan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("paid-" + UUID.randomUUID())
                .priceMinor(1999L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
        createdPlanIds.add(paidPlan.getId());
        assertThrows(
                ResponseStatusException.class,
                () -> planManagementService.setDefaultPlan(paidPlan.getId(), adminEmail)
        );

        assertThrows(
                ResponseStatusException.class,
                () -> planManagementService.unpublish(defaultFreePlanId, adminEmail)
        );
        assertThrows(
                ResponseStatusException.class,
                () -> planManagementService.deleteDraft(defaultFreePlanId, adminEmail)
        );
    }

    @Test
    void shouldReplaceDefaultPlanSafelyAndHandleConcurrentUpdates() throws Exception {
        SubscriptionPlan secondFree = createFreePlan("free-second-" + UUID.randomUUID(), true);

        SubscriptionPlanResponse replaced = planManagementService.setDefaultPlan(secondFree.getId(), adminEmail);
        assertTrue(replaced.defaultPlan());
        assertFalse(planRepository.findById(defaultFreePlanId).orElseThrow().isDefaultPlan());

        // Now original default can be unpublished and converted to paid
        planManagementService.unpublish(defaultFreePlanId, adminEmail);
        SubscriptionPlanResponse converted = planManagementService.updatePlan(
                defaultFreePlanId,
                new PlanMetadataRequest("converted-" + UUID.randomUUID(), "Converted", 999L, "USD", BillingInterval.MONTH, 1),
                adminEmail
        );
        assertEquals(999L, converted.priceMinor());

        // Concurrent default updates between two eligible published free plans
        SubscriptionPlan thirdFree = createFreePlan("free-third-" + UUID.randomUUID(), true);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Long> candidates = List.of(secondFree.getId(), thirdFree.getId());
        List<Future<SubscriptionPlanResponse>> futures = new ArrayList<>();
        for (Long candidateId : candidates) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return planManagementService.setDefaultPlan(candidateId, adminEmail);
            }));
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<SubscriptionPlanResponse> future : futures) {
            future.get(10, TimeUnit.SECONDS);
        }
        executor.shutdownNow();

        Integer defaultCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM subscription_plans WHERE is_default = TRUE",
                Integer.class
        );
        assertEquals(1, defaultCount);
    }

    @Test
    void shouldPreserveActivePaidPlanAndFallbackToFreeOnExpiryWithoutResettingMonthlyUsage() {
        User user = userRepository.saveAndFlush(User.builder()
                .email("paid-fallback-" + UUID.randomUUID() + "@example.com")
                .passwordHash("hash")
                .emailVerified(true)
                .role(UserRole.USER)
                .build());
        createdUserIds.add(user.getId());

        SubscriptionPlan paidPlan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("pro-plan-" + UUID.randomUUID())
                .priceMinor(1999L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
        createdPlanIds.add(paidPlan.getId());

        UserSubscription paidSub = subscriptionService.assignPublishedPlan(user.getId(), paidPlan.getId());

        String usageMonth = "2026-12";
        jdbcTemplate.update(
                "INSERT INTO monthly_user_dm_usage (user_id, usage_month, used_count, reserved_count) VALUES (?, ?, ?, ?)",
                user.getId(), usageMonth, 12L, 1L
        );

        Optional<UserSubscription> preserved = subscriptionService.ensureDefaultFreeSubscriptionIfEligible(user.getId());
        assertTrue(preserved.isPresent());
        assertEquals(paidSub.getId(), preserved.get().getId());
        assertEquals(paidPlan.getId(), preserved.get().getPlan().getId());

        Instant pastStart = clock.instant().minus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        Instant pastExpiry = clock.instant().minus(5, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
        jdbcTemplate.update(
                "UPDATE user_subscriptions SET starts_at = ?, expires_at = ? WHERE id = ?",
                java.sql.Timestamp.from(pastStart),
                java.sql.Timestamp.from(pastExpiry),
                paidSub.getId()
        );

        CurrentSubscriptionResponse afterExpiry = subscriptionReadService.getCurrentSubscription(user.getEmail());
        assertEquals("AVAILABLE", afterExpiry.status());
        assertNotNull(afterExpiry.subscription());
        assertEquals(defaultFreePlanId, afterExpiry.subscription().planId());

        UserSubscription reloadedPaid = subscriptionRepository.findById(paidSub.getId()).orElseThrow();
        assertEquals(SubscriptionStatus.EXPIRED, reloadedPaid.getStatus());

        Long usedCount = jdbcTemplate.queryForObject(
                "SELECT used_count FROM monthly_user_dm_usage WHERE user_id = ? AND usage_month = ?",
                Long.class, user.getId(), usageMonth
        );
        assertEquals(12L, usedCount);
    }
}
