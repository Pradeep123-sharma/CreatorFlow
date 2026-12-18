package com.autodm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record PlanEntitlementsRequest(
        @NotNull List<@Valid PlanEntitlementRequest> entitlements
) {
}
