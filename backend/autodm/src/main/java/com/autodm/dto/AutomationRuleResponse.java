
package com.autodm.dto;

import com.autodm.enums.MatchType;

import java.time.Instant;

public record AutomationRuleResponse(

        Long id,

        Long instagramAccountId,

        String instagramUsername,

        String name,

        String keyword,

        MatchType matchType,

        String mediaId,

        String replyMessage,

        boolean active,

        int priority,

        Instant createdAt,

        Instant updatedAt

) {
}
