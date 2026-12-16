package com.autodm.dto;

import java.time.Instant;

public record AdminUserResponse(
        Long id,
        String email,
        String role,
        boolean emailVerified,
        Instant emailVerifiedAt,
        boolean suspended,
        Instant suspendedAt,
        String suspendedReason,
        long connectedAccountsCount,
        long monthlyDmSentCount,
        Instant createdAt
) {
}
