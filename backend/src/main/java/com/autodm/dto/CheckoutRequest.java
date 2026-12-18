package com.autodm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CheckoutRequest(
        @NotNull @Positive Long planId,
        @NotBlank @Size(max = 128) String idempotencyKey,
        @Size(max = 60) String firstName,
        @Size(max = 20) String phone
) {

    public CheckoutRequest(Long planId, String idempotencyKey) {
        this(planId, idempotencyKey, null, null);
    }
}
