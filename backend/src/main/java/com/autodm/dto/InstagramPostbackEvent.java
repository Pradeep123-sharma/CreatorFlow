package com.autodm.dto;

public record InstagramPostbackEvent(
        String igAccountId,
        String senderId,
        String recipientId,
        String payload,
        String title,
        String messageId,
        Long eventTimestamp
) {
}
