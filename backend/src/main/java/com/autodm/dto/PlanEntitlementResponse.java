package com.autodm.dto;

import com.autodm.enums.EntitlementType;

public record PlanEntitlementResponse(
        String key,
        EntitlementType type,
        Boolean booleanValue,
        Long numericValue
) {
}
