package com.autodm.dto;

public record InstagramMessageEvent(
        String igAccountId,
        String senderId,
        String recipientId,
        String text,
        String quickReplyPayload,
        String messageId,
        Long eventTimestamp
) {
}
