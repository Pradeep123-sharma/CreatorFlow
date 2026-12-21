package com.autodm.dto;

import java.time.Instant;

public record UserProfileResponse(
        Long id,
        String email,
        String fullName,
        boolean emailVerified,
        String pendingEmail,
        String role,
        Instant createdAt
) {
    public UserProfileResponse(
            Long id,
            String email,
            boolean emailVerified,
            String role,
            Instant createdAt
    ) {
        this(id, email, null, emailVerified, null, role, createdAt);
    }
}
