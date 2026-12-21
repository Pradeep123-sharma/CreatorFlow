package com.autodm.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeEmailRequest(
        @NotBlank(message = "New email is required")
        @Email(message = "Invalid email address")
        @Size(max = 255, message = "Email must be 255 characters or fewer")
        String newEmail,

        @NotBlank(message = "Current password is required")
        @Size(max = 72, message = "Current password is invalid")
        String currentPassword
) {
}
