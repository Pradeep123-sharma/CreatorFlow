package com.autodm.dto;

import com.autodm.enums.EntitlementType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record PlanEntitlementRequest(
        @NotBlank @Size(max = 100) String key,
        @NotNull EntitlementType type,
        Boolean booleanValue,
        @PositiveOrZero Long numericValue
) {
}
