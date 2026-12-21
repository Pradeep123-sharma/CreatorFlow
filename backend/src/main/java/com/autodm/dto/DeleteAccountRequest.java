package com.autodm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeleteAccountRequest(
        @NotBlank(message = "Current password is required")
        @Size(max = 72, message = "Current password is invalid")
        String currentPassword,

        @NotBlank(message = "Confirmation is required")
        @Size(max = 32)
        String confirmation
) {
}
