package com.autodm;

import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.service.SubscriptionService;

import java.util.UUID;

public final class TestPlanHelper {

    private TestPlanHelper() {
    }

    public static void grantFullTestPlan(
            SubscriptionPlanRepository planRepository,
            PlanEntitlementRepository entitlementRepository,
            SubscriptionService subscriptionService,
            Long... userIds
    ) {
        SubscriptionPlan plan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("test-plan-" + UUID.randomUUID())
                .priceMinor(1999L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());

        saveNumeric(entitlementRepository, plan, PlanFeatureKey.MONTHLY_DM, 1000L);
        saveNumeric(entitlementRepository, plan, PlanFeatureKey.INSTAGRAM_ACCOUNTS, 10L);
        saveNumeric(entitlementRepository, plan, PlanFeatureKey.AUTOMATION_RULES, 100L);
        saveBoolean(entitlementRepository, plan, PlanFeatureKey.KEYWORD_MATCHING, true);
        saveBoolean(entitlementRepository, plan, PlanFeatureKey.MEDIA_TARGETING, true);
        saveBoolean(entitlementRepository, plan, PlanFeatureKey.FOLLOW_GATE, true);
        saveBoolean(entitlementRepository, plan, PlanFeatureKey.REPLY_VARIANTS, true);
        saveBoolean(entitlementRepository, plan, PlanFeatureKey.PUBLIC_REPLIES, true);
        saveBoolean(entitlementRepository, plan, PlanFeatureKey.DM_CARDS, true);

        for (Long userId : userIds) {
            subscriptionService.assignPublishedPlan(userId, plan.getId());
        }
    }

    private static void saveNumeric(
            PlanEntitlementRepository entitlementRepository,
            SubscriptionPlan plan,
            PlanFeatureKey key,
            long value
    ) {
        entitlementRepository.saveAndFlush(PlanEntitlement.builder()
                .plan(plan)
                .entitlementKey(key.key())
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(value)
                .build());
    }

    private static void saveBoolean(
            PlanEntitlementRepository entitlementRepository,
            SubscriptionPlan plan,
            PlanFeatureKey key,
            boolean value
    ) {
        entitlementRepository.saveAndFlush(PlanEntitlement.builder()
                .plan(plan)
                .entitlementKey(key.key())
                .entitlementType(EntitlementType.BOOLEAN)
                .booleanValue(value)
                .build());
    }
}
