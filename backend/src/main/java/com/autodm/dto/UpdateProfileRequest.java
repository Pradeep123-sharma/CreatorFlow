package com.autodm.dto;

import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(max = 120, message = "Full name must be 120 characters or fewer")
        String fullName
) {
}
