package com.autodm.dto;

import java.time.Instant;

public record AdminAuditLogResponse(
        Long id,
        Long adminUserId,
        String adminEmail,
        String action,
        String targetType,
        String targetId,
        String details,
        Instant createdAt
) {
}
