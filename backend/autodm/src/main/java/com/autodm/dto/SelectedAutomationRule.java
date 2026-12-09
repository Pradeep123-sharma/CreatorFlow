
package com.autodm.dto;

public record SelectedAutomationRule(
        Long ruleId,
        Long userId,
        Long instagramAccountId,
        String igAccountId,
        String commentId,
        String mediaId,
        String commenterId,
        String replyMessage
) {
}
