package com.autodm.dto;

public record AutomationReplyVariantResponse(
        Long id,
        String replyMessage,
        int weight,
        int position,
        boolean active
) {
}
