package com.autodm.dto;

public record SelectedAutomationRule(
        Long ruleId,
        Long replyVariantId,
        Long dmCardId,
        DmCardPayload dmCard,
        Long userId,
        Long instagramAccountId,
        String igAccountId,
        String commentId,
        String mediaId,
        String commenterId,
        String replyMessage,
        Long publicReplyId,
        String publicReplyMessage,
        boolean followGateEnabled,
        String followGateMessage,
        String followGateFollowButtonTitle,
        String followGateDoneButtonTitle,
        String instagramUsername,
        String ruleName,
        String commenterUsername,
        String commentText
) {
    public SelectedAutomationRule(
            Long ruleId,
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String replyMessage
    ) {
        this(ruleId, null, null, null, userId, instagramAccountId, igAccountId, commentId, mediaId, commenterId, replyMessage, null, null, false, null, null, null, null, null, null, null);
    }

    public SelectedAutomationRule(
            Long ruleId,
            Long replyVariantId,
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String replyMessage
    ) {
        this(ruleId, replyVariantId, null, null, userId, instagramAccountId, igAccountId, commentId, mediaId, commenterId, replyMessage, null, null, false, null, null, null, null, null, null, null);
    }

    public SelectedAutomationRule(
            Long ruleId,
            Long replyVariantId,
            Long dmCardId,
            DmCardPayload dmCard,
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String replyMessage
    ) {
        this(ruleId, replyVariantId, dmCardId, dmCard, userId, instagramAccountId, igAccountId, commentId, mediaId, commenterId, replyMessage, null, null, false, null, null, null, null, null, null, null);
    }

    public SelectedAutomationRule(
            Long ruleId,
            Long replyVariantId,
            Long dmCardId,
            DmCardPayload dmCard,
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String replyMessage,
            Long publicReplyId,
            String publicReplyMessage
    ) {
        this(ruleId, replyVariantId, dmCardId, dmCard, userId, instagramAccountId, igAccountId, commentId, mediaId, commenterId, replyMessage, publicReplyId, publicReplyMessage, false, null, null, null, null, null, null, null);
    }

    public SelectedAutomationRule(
            Long ruleId,
            Long replyVariantId,
            Long dmCardId,
            DmCardPayload dmCard,
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String replyMessage,
            Long publicReplyId,
            String publicReplyMessage,
            boolean followGateEnabled,
            String followGateMessage,
            String instagramUsername
    ) {
        this(ruleId, replyVariantId, dmCardId, dmCard, userId, instagramAccountId, igAccountId, commentId, mediaId, commenterId, replyMessage, publicReplyId, publicReplyMessage, followGateEnabled, followGateMessage, null, null, instagramUsername, null, null, null);
    }

    public SelectedAutomationRule(
            Long ruleId,
            Long replyVariantId,
            Long dmCardId,
            DmCardPayload dmCard,
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String replyMessage,
            Long publicReplyId,
            String publicReplyMessage,
            boolean followGateEnabled,
            String followGateMessage,
            String followGateFollowButtonTitle,
            String followGateDoneButtonTitle,
            String instagramUsername
    ) {
        this(ruleId, replyVariantId, dmCardId, dmCard, userId, instagramAccountId, igAccountId, commentId, mediaId, commenterId, replyMessage, publicReplyId, publicReplyMessage, followGateEnabled, followGateMessage, followGateFollowButtonTitle, followGateDoneButtonTitle, instagramUsername, null, null, null);
    }
}
