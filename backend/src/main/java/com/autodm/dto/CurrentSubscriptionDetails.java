package com.autodm.dto;

import com.autodm.enums.BillingInterval;
import com.autodm.enums.SubscriptionStatus;

import java.time.Instant;

public record CurrentSubscriptionDetails(
        Long id,
        Long planId,
        String planName,
        Long priceMinor,
        String currency,
        BillingInterval billingInterval,
        int billingIntervalCount,
        SubscriptionStatus status,
        Instant startsAt,
        Instant expiresAt
) {
}
