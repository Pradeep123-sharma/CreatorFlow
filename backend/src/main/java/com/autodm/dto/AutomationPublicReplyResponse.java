package com.autodm.dto;

public record AutomationPublicReplyResponse(
        Long id,
        String replyMessage,
        int position,
        boolean active
) {
}
