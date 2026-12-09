
package com.autodm.dto;

import com.autodm.enums.MatchType;

public record UpdateAutomationRuleRequest(

        String name,

        String keyword,

        MatchType matchType,

        String mediaId,

        String replyMessage,

        Boolean active,

        Integer priority

) {
}
