package com.autodm.dto;

import com.autodm.enums.MessageDeliveryStatus;

import java.time.Instant;

public record MessageDeliveryResponse(
        Long id,
        Long instagramAccountId,
        String instagramUsername,
        String igAccountId,
        Long automationRuleId,
        String automationRuleName,
        String commentId,
        String commentText,
        String commenterUsername,
        String mediaId,
        String replyMessage,
        MessageDeliveryStatus status,
        int attemptCount,
        String errorCode,
        Instant createdAt,
        Instant updatedAt,
        Instant sentAt
) {
}
