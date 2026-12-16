package com.autodm.dto;

import java.time.Instant;

public record UserProfileResponse(
        Long id,
        String email,
        boolean emailVerified,
        String role,
        Instant createdAt
) {
}
