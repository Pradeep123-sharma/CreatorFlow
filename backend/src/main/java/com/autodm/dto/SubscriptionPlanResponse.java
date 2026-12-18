package com.autodm.dto;

import com.autodm.enums.BillingInterval;

import java.util.List;

public record SubscriptionPlanResponse(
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
