package com.autodm.dto;

import com.autodm.enums.BillingInterval;

import java.util.List;

public record SubscriptionPlanResponse(
        Long id,
        String code,
        String name,
        String description,
        Long priceMinor,
        Long referencePriceMinor,
        Long effectiveMonthlyPriceMinor,
        String currency,
        BillingInterval billingInterval,
        int billingIntervalCount,
        boolean published,
        boolean active,
        boolean enterprise,
        String badgeText,
        String enterpriseLimits,
        String salesContactUrl,
        boolean defaultPlan,
        List<PlanEntitlementResponse> entitlements
) {
    public SubscriptionPlanResponse(
            Long id,
            String name,
            String description,
            Long priceMinor,
            String currency,
            BillingInterval billingInterval,
            int billingIntervalCount,
            boolean published,
            boolean defaultPlan,
            List<PlanEntitlementResponse> entitlements
    ) {
        this(
                id,
                null,
                name,
                description,
                priceMinor,
                null,
                null,
                currency,
                billingInterval,
                billingIntervalCount,
                published,
                true,
                false,
                null,
                null,
                null,
                defaultPlan,
                entitlements
        );
    }

    public SubscriptionPlanResponse(
            Long id,
            String name,
            String description,
            Long priceMinor,
            String currency,
            BillingInterval billingInterval,
            int billingIntervalCount,
            boolean published,
            List<PlanEntitlementResponse> entitlements
    ) {
        this(id, name, description, priceMinor, currency, billingInterval, billingIntervalCount, published, false, entitlements);
    }
}
