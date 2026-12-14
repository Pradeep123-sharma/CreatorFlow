package com.autodm.dto;

import com.autodm.enums.MatchType;

public record AutomationKeywordResponse(
        Long id,
        String keyword,
        MatchType matchType
) {
}
