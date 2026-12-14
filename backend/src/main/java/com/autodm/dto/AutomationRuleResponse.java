package com.autodm.dto;

import com.autodm.enums.MatchType;

import java.time.Instant;
import java.util.List;

public record AutomationRuleResponse(

        Long id,

        Long instagramAccountId,

        String instagramUsername,

        String name,

        String keyword,

        MatchType matchType,

        List<AutomationKeywordResponse> keywords,

        String mediaId,

        List<String> mediaIds,

        String replyMessage,

        List<AutomationReplyVariantResponse> replyVariants,

        List<AutomationPublicReplyResponse> publicReplies,

        DmCardResponse dmCard,

        boolean active,

        int priority,

        boolean followGateEnabled,

        String followGateMessage,

        String followGateFollowButtonTitle,

        String followGateDoneButtonTitle,

        Instant createdAt,

        Instant updatedAt

) {
}
