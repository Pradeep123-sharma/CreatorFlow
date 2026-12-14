package com.autodm.dto;

public record AutomationPublicReplyRequest(
        String replyMessage,
        Integer position,
        Boolean active
) {
    public AutomationPublicReplyRequest(String replyMessage) {
        this(replyMessage, null, true);
    }
}
