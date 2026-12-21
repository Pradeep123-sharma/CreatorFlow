package com.autodm.dto;

import com.autodm.enums.BillingInterval;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record PlanMetadataRequest(
        @Size(max = 50) @Pattern(regexp = "^[A-Z0-9_]+$") String code,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 2000) String description,
        @NotNull @PositiveOrZero Long priceMinor,
        @PositiveOrZero Long referencePriceMinor,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @NotNull BillingInterval billingInterval,
        @Min(1) int billingIntervalCount,
        Boolean active,
        Boolean enterprise,
        @Size(max = 50) String badgeText,
        @Size(max = 2000) String enterpriseLimits
) {
    public PlanMetadataRequest(
            String name,
            String description,
            Long priceMinor,
            String currency,
            BillingInterval billingInterval,
            int billingIntervalCount
    ) {
        this(null, name, description, priceMinor, null, currency, billingInterval, billingIntervalCount, true, false, null, null);
    }
}
