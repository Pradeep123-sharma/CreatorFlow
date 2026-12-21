package com.autodm.dto;

import java.time.Instant;

public record ActiveSessionResponse(
        Long id,
        boolean current,
        String userAgent,
        String ipAddress,
        Instant createdAt,
        Instant lastActiveAt
) {
}
