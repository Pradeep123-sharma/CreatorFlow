package com.autodm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyEmailRequest(

        @NotBlank(message = "Verification token is required")
        @Size(max = 256, message = "Invalid verification token")
        String token

) {}
