package com.autodm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmEmailChangeRequest(
        @NotBlank(message = "Verification token is required")
        @Size(max = 255)
        String token
) {
}
