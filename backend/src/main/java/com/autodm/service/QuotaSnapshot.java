package com.autodm.service;

public record QuotaSnapshot(
        String usageMonth,
        long limit,
        long used,
        long reserved,
        long remaining
) {
}
