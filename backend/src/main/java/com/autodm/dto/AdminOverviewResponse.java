package com.autodm.dto;

import java.util.Map;

public record AdminOverviewResponse(
        long totalUsers,
        long verifiedUsers,
        long suspendedUsers,
        long adminUsers,
        long totalInstagramAccounts,
        long expiringSoonAccounts,
        long tokenRefreshErrorAccounts,
        long totalAutomationRules,
        long activeAutomationRules,
        long currentMonthSentDms,
        String currentMonth,
        long totalComplianceRequests,
        Map<String, Long> deliveriesByStatus,
        Map<String, Long> webhooksByStatus
) {
}
