package com.autodm.dto;

import com.autodm.enums.ActivityEventType;

import java.time.Instant;

public record ActivityLogResponse(
        Long id,
        Long instagramAccountId,
        String instagramUsername,
        Long automationRuleId,
        String ruleName,
        Long webhookEventId,
        String commentId,
        String commenterUsername,
        String commentText,
        ActivityEventType eventType,
        String details,
        Instant createdAt
) {
}
