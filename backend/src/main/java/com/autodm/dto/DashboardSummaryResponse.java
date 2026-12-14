package com.autodm.dto;

import java.util.List;

public record DashboardSummaryResponse(
        long connectedAccountsCount,
        long totalRulesCount,
        long activeRulesCount,
        long totalWebhookEventsCount,
        long processedWebhookEventsCount,
        long skippedWebhookEventsCount,
        long failedWebhookEventsCount,
        long pendingWebhookEventsCount,
        long acceptedRepliesCount,
        long failedDeliveriesCount,
        long unknownDeliveriesCount,
        long skippedDeliveriesCount,
        long pendingDeliveriesCount,
        List<MessageDeliveryResponse> recentDeliveries,
        String currentMonth,
        long monthlyDmCount,
        List<AccountMonthlyDmUsageResponse> monthlyDmUsageByAccount
) {
    public DashboardSummaryResponse(
            long connectedAccountsCount,
            long totalRulesCount,
            long activeRulesCount,
            long totalWebhookEventsCount,
            long processedWebhookEventsCount,
            long skippedWebhookEventsCount,
            long failedWebhookEventsCount,
            long pendingWebhookEventsCount,
            long acceptedRepliesCount,
            long failedDeliveriesCount,
            long unknownDeliveriesCount,
            long skippedDeliveriesCount,
            long pendingDeliveriesCount,
            List<MessageDeliveryResponse> recentDeliveries
    ) {
        this(
                connectedAccountsCount,
                totalRulesCount,
                activeRulesCount,
                totalWebhookEventsCount,
                processedWebhookEventsCount,
                skippedWebhookEventsCount,
                failedWebhookEventsCount,
                pendingWebhookEventsCount,
                acceptedRepliesCount,
                failedDeliveriesCount,
                unknownDeliveriesCount,
                skippedDeliveriesCount,
                pendingDeliveriesCount,
                recentDeliveries,
                null,
                0L,
                List.of()
        );
    }
}
