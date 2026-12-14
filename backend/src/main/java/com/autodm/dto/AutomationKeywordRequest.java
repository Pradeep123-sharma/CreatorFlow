package com.autodm.dto;

import com.autodm.enums.MatchType;

public record AutomationKeywordRequest(
        String keyword,
        MatchType matchType
) {
}
