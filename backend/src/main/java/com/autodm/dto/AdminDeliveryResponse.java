package com.autodm.dto;

import java.time.Instant;

public record AdminDeliveryResponse(
        Long id,
        Long userId,
        String ownerEmail,
        String igAccountId,
        String instagramUsername,
        String automationRuleName,
        String commentId,
        String commenterUsername,
        String status,
        int attemptCount,
        String errorCode,
        Instant sentAt,
        Instant createdAt
) {
}
