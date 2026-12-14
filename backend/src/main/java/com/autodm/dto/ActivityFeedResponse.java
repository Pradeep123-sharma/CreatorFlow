package com.autodm.dto;

import java.util.List;

public record ActivityFeedResponse(
        List<ActivityLogResponse> items,
        long latestId,
        String currentMonth,
        long monthlyDmCount,
        List<AccountMonthlyDmUsageResponse> monthlyDmUsageByAccount
) {
}
