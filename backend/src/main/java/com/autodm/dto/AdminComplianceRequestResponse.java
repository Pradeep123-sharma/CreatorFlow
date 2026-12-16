package com.autodm.dto;

import java.time.Instant;

public record AdminComplianceRequestResponse(
        Long id,
        String requestType,
        String metaUserId,
        String confirmationCode,
        String status,
        int accountsAffected,
        String details,
        Instant requestedAt,
        Instant completedAt
) {
}
