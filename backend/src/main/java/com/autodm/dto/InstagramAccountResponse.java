package com.autodm.dto;

import java.time.Instant;

public record InstagramAccountResponse(
        Long id,
        String igUserId,
        String username,
        Instant tokenExpiresAt,
        boolean tokenExpired
) {
}
