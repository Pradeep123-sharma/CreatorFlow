package com.autodm.dto;

import java.util.List;

public record CurrentSubscriptionResponse(
        String status,
        CurrentSubscriptionDetails subscription,
        List<PlanEntitlementResponse> entitlements
) {
}
