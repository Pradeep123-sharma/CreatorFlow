package com.autodm.repository;

import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.SubscriptionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubscriptionRepositoryTest {

    @Autowired
    private SubscriptionPlanRepository subscriptionPlanRepository;

    @Autowired
    private PlanEntitlementRepository planEntitlementRepository;

    @Autowired
    private UserSubscriptionRepository userSubscriptionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void verifyTestDatabase() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Subscription repository tests must run only on auto_dm_test or auto_dm_test_isolated");
        }
    }

    @Test
    void shouldPersistPlansAndEntitlementsAndFindPublishedPlans() {
        SubscriptionPlan publishedPlan = subscriptionPlanRepository.saveAndFlush(
                createPlan("published"));
        publishedPlan.setPublished(true);
        subscriptionPlanRepository.saveAndFlush(publishedPlan);

        SubscriptionPlan unpublishedPlan = subscriptionPlanRepository.saveAndFlush(
                createPlan("unpublished"));

        planEntitlementRepository.saveAndFlush(
                PlanEntitlement.builder()
                        .plan(publishedPlan)
                        .entitlementKey("feature.enabled")
                        .entitlementType(EntitlementType.BOOLEAN)
                        .booleanValue(true)
                        .build());
        planEntitlementRepository.saveAndFlush(
                PlanEntitlement.builder()
                        .plan(publishedPlan)
                        .entitlementKey("feature.limit")
                        .entitlementType(EntitlementType.INTEGER)
                        .numericValue(25L)
                        .build());

        entityManager.clear();

        List<PlanEntitlement> entitlements =
                planEntitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(publishedPlan.getId());
        assertEquals(List.of("feature.enabled", "feature.limit"),
                entitlements.stream().map(PlanEntitlement::getEntitlementKey).toList());
        assertFalse(entityManagerFactory.getPersistenceUnitUtil().isLoaded(entitlements.get(0), "plan"));
        assertEquals(Boolean.TRUE, entitlements.get(0).getBooleanValue());
        assertEquals(25L, entitlements.get(1).getNumericValue());
        assertEquals(publishedPlan.getId(), entitlements.get(0).getPlan().getId());

        List<SubscriptionPlan> publishedPlans =
                subscriptionPlanRepository.findAllByPublishedTrueOrderByPriceMinorAscIdAsc();
        assertTrue(publishedPlans.stream().anyMatch(plan -> plan.getId().equals(publishedPlan.getId())));
        assertFalse(publishedPlans.stream().anyMatch(plan -> plan.getId().equals(unpublishedPlan.getId())));
    }

    @Test
    void shouldFindUserAndExpiredSubscriptionsWithoutChangingPriceSnapshots() {
        User user = userRepository.saveAndFlush(User.builder()
                .email(UUID.randomUUID() + "@example.com")
                .passwordHash("test-password-hash")
                .build());
        SubscriptionPlan plan = subscriptionPlanRepository.saveAndFlush(createPlan("snapshot"));

        Instant now = Instant.now();
        UserSubscription expiredSubscription = userSubscriptionRepository.saveAndFlush(
                createSubscription(user, plan, now.minusSeconds(172_800), now.minusSeconds(86_400)));
        UserSubscription currentSubscription = userSubscriptionRepository.saveAndFlush(
                createSubscription(user, plan, now.minusSeconds(86_400), now.plusSeconds(86_400)));

        plan.setPriceMinor(2500L);
        plan.setCurrency("USD");
        subscriptionPlanRepository.saveAndFlush(plan);
        entityManager.clear();

        UserSubscription reloaded = userSubscriptionRepository.findById(expiredSubscription.getId())
                .orElseThrow();
        assertEquals(1250L, reloaded.getPriceMinor());
        assertEquals("EUR", reloaded.getCurrency());
        assertEquals(BillingInterval.MONTH, reloaded.getBillingInterval());
        assertEquals(SubscriptionStatus.ACTIVE, reloaded.getStatus());
        assertEquals(user.getId(), reloaded.getUser().getId());
        assertEquals(plan.getId(), reloaded.getPlan().getId());

        List<UserSubscription> userSubscriptions =
                userSubscriptionRepository.findAllByUser_IdOrderByCreatedAtDesc(user.getId());
        assertEquals(2, userSubscriptions.size());
        assertTrue(userSubscriptions.stream()
                .anyMatch(subscription -> subscription.getId().equals(currentSubscription.getId())));

        List<UserSubscription> expiredSubscriptions =
                userSubscriptionRepository.findAllByExpiresAtBefore(now);
        assertTrue(expiredSubscriptions.stream()
                .anyMatch(subscription -> subscription.getId().equals(expiredSubscription.getId())));
        assertFalse(expiredSubscriptions.stream()
                .anyMatch(subscription -> subscription.getId().equals(currentSubscription.getId())));
    }

    private SubscriptionPlan createPlan(String suffix) {
        return SubscriptionPlan.builder()
                .name("test-" + suffix + "-" + UUID.randomUUID())
                .priceMinor(1250L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .build();
    }

    private UserSubscription createSubscription(
            User user,
            SubscriptionPlan plan,
            Instant startsAt,
            Instant expiresAt
    ) {
        return UserSubscription.builder()
                .user(user)
                .plan(plan)
                .priceMinor(1250L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(startsAt)
                .expiresAt(expiresAt)
                .build();
    }
}
