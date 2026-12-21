package com.autodm.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContactRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
        String fullName,

        @NotBlank(message = "Email address is required")
        @Email(message = "Please enter a valid email address")
        @Size(max = 254, message = "Email address is too long")
        String email,

        @NotBlank(message = "Subject is required")
        @Size(min = 3, max = 160, message = "Subject must be between 3 and 160 characters")
        String subject,

        @NotBlank(message = "Message is required")
        @Size(min = 10, max = 3000, message = "Message must be between 10 and 3000 characters")
        String message,

        @Size(max = 200, message = "Invalid submission")
        String website
) {
}
