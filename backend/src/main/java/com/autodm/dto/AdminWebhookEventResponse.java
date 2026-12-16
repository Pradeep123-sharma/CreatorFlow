package com.autodm.dto;

import java.time.Instant;

public record AdminWebhookEventResponse(
        Long id,
        Long userId,
        String ownerEmail,
        String igAccountId,
        String instagramUsername,
        String commentId,
        String commenterUsername,
        String commentText,
        String mediaId,
        String status,
        int retryCount,
        String lastErrorCode,
        Instant nextAttemptAt,
        Instant processedAt,
        Instant createdAt
) {
}
