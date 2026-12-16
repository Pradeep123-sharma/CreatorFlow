package com.autodm.dto;

import java.time.Instant;

public record AdminInstagramAccountResponse(
        Long id,
        Long userId,
        String ownerEmail,
        String igUserId,
        String username,
        Instant tokenExpiresAt,
        boolean expired,
        Instant tokenRefreshAttemptedAt,
        String tokenRefreshError,
        Instant createdAt
) {
}
