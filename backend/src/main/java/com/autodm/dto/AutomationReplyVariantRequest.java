package com.autodm.dto;

public record AutomationReplyVariantRequest(
        String replyMessage,
        Integer weight,
        Integer position,
        Boolean active
) {
    public AutomationReplyVariantRequest(String replyMessage) {
        this(replyMessage, 1, null, true);
    }
}
