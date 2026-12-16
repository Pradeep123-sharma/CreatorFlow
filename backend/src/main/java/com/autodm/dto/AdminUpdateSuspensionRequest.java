package com.autodm.dto;

import jakarta.validation.constraints.Size;

public record AdminUpdateSuspensionRequest(
        boolean suspended,
        @Size(max = 255, message = "Suspension reason must be 255 characters or less")
        String reason
) {
}
