package com.autodm.dto;

import com.autodm.enums.MatchType;

import java.util.List;

public record CreateAutomationRuleRequest(

        Long instagramAccountId,

        String name,

        String keyword,

        MatchType matchType,

        List<AutomationKeywordRequest> keywords,

        String mediaId,

        List<String> mediaIds,

        String replyMessage,

        List<AutomationReplyVariantRequest> replyVariants,

        List<AutomationPublicReplyRequest> publicReplies,

        DmCardRequest dmCard,

        Boolean active,

        Integer priority,

        Boolean followGateEnabled,

        String followGateMessage,

        String followGateFollowButtonTitle,

        String followGateDoneButtonTitle

) {

    public CreateAutomationRuleRequest(
            Long instagramAccountId,
            String name,
            String keyword,
            MatchType matchType,
            String mediaId,
            String replyMessage,
            Boolean active,
            Integer priority
    ) {
        this(instagramAccountId, name, keyword, matchType, null, mediaId, null, replyMessage, null, null, null, active, priority, null, null, null, null);
    }

    public CreateAutomationRuleRequest(
            Long instagramAccountId,
            String name,
            String keyword,
            MatchType matchType,
            List<AutomationKeywordRequest> keywords,
            String mediaId,
            String replyMessage,
            Boolean active,
            Integer priority
    ) {
        this(instagramAccountId, name, keyword, matchType, keywords, mediaId, null, replyMessage, null, null, null, active, priority, null, null, null, null);
    }

    public CreateAutomationRuleRequest(
            Long instagramAccountId,
            String name,
            String keyword,
            MatchType matchType,
            List<AutomationKeywordRequest> keywords,
            String mediaId,
            String replyMessage,
            List<AutomationReplyVariantRequest> replyVariants,
            Boolean active,
            Integer priority
    ) {
        this(instagramAccountId, name, keyword, matchType, keywords, mediaId, null, replyMessage, replyVariants, null, null, active, priority, null, null, null, null);
    }

    public CreateAutomationRuleRequest(
            Long instagramAccountId,
            String name,
            String keyword,
            MatchType matchType,
            List<AutomationKeywordRequest> keywords,
            String mediaId,
            String replyMessage,
            List<AutomationReplyVariantRequest> replyVariants,
            DmCardRequest dmCard,
            Boolean active,
            Integer priority
    ) {
        this(instagramAccountId, name, keyword, matchType, keywords, mediaId, null, replyMessage, replyVariants, null, dmCard, active, priority, null, null, null, null);
    }

    public CreateAutomationRuleRequest(
            Long instagramAccountId,
            String name,
            String keyword,
            MatchType matchType,
            List<AutomationKeywordRequest> keywords,
            String mediaId,
            List<String> mediaIds,
            String replyMessage,
            List<AutomationReplyVariantRequest> replyVariants,
            DmCardRequest dmCard,
            Boolean active,
            Integer priority
    ) {
        this(instagramAccountId, name, keyword, matchType, keywords, mediaId, mediaIds, replyMessage, replyVariants, null, dmCard, active, priority, null, null, null, null);
    }

    public CreateAutomationRuleRequest(
            Long instagramAccountId,
            String name,
            String keyword,
            MatchType matchType,
            List<AutomationKeywordRequest> keywords,
            String mediaId,
            List<String> mediaIds,
            String replyMessage,
            List<AutomationReplyVariantRequest> replyVariants,
            List<AutomationPublicReplyRequest> publicReplies,
            DmCardRequest dmCard,
            Boolean active,
            Integer priority
    ) {
        this(instagramAccountId, name, keyword, matchType, keywords, mediaId, mediaIds, replyMessage, replyVariants, publicReplies, dmCard, active, priority, null, null, null, null);
    }

    public CreateAutomationRuleRequest(
            Long instagramAccountId,
            String name,
            String keyword,
            MatchType matchType,
            List<AutomationKeywordRequest> keywords,
            String mediaId,
            List<String> mediaIds,
            String replyMessage,
            List<AutomationReplyVariantRequest> replyVariants,
            List<AutomationPublicReplyRequest> publicReplies,
            DmCardRequest dmCard,
            Boolean active,
            Integer priority,
            Boolean followGateEnabled,
            String followGateMessage
    ) {
        this(instagramAccountId, name, keyword, matchType, keywords, mediaId, mediaIds, replyMessage, replyVariants, publicReplies, dmCard, active, priority, followGateEnabled, followGateMessage, null, null);
    }
}
