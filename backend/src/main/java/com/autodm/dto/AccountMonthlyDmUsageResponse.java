package com.autodm.dto;

public record AccountMonthlyDmUsageResponse(
        Long instagramAccountId,
        String igUserId,
        String username,
        String usageMonth,
        long sentCount
) {
}
