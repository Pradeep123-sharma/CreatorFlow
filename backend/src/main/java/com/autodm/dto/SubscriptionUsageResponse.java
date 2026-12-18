package com.autodm.dto;

public record SubscriptionUsageResponse(
        String status,
        String usageMonth,
        Long limit,
        Long used,
        Long reserved,
        Long remaining
) {
}
