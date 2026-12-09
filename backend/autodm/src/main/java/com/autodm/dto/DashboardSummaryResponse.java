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
        List<MessageDeliveryResponse> recentDeliveries
) {
}
