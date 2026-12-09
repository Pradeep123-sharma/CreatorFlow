
package com.autodm.dto;

import com.autodm.enums.MatchType;

public record CreateAutomationRuleRequest(

        Long instagramAccountId,

        String name,

        String keyword,

        MatchType matchType,

        String mediaId,

        String replyMessage,

        Boolean active,

        Integer priority

) {
}
