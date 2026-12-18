package com.autodm.dto;

import com.autodm.enums.BillingInterval;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;

import java.time.Instant;
import java.util.Map;

public record PaymentResponse(
        Long id,
        String merchantTransactionId,
        PaymentProvider provider,
        PaymentStatus status,
        Long amountMinor,
        String currency,
        String planName,
        Long priceMinorSnapshot,
        String currencySnapshot,
        BillingInterval billingIntervalSnapshot,
        int billingIntervalCountSnapshot,
        Instant createdAt,
        Instant completedAt,
        String checkoutUrl,
        Map<String, String> checkoutFields,
        Long activatedSubscriptionId
) {

    public PaymentResponse(
            Long id,
            String merchantTransactionId,
            PaymentProvider provider,
            PaymentStatus status,
            Long amountMinor,
            String currency,
            String planName,
            Long priceMinorSnapshot,
            String currencySnapshot,
            BillingInterval billingIntervalSnapshot,
            int billingIntervalCountSnapshot,
            Instant createdAt,
            Instant completedAt
    ) {
        this(
                id,
                merchantTransactionId,
                provider,
                status,
                amountMinor,
                currency,
                planName,
                priceMinorSnapshot,
                currencySnapshot,
                billingIntervalSnapshot,
                billingIntervalCountSnapshot,
                createdAt,
                completedAt,
                null,
                Map.of(),
                null
        );
    }

    public PaymentResponse(
            Long id,
            String merchantTransactionId,
            PaymentProvider provider,
            PaymentStatus status,
            Long amountMinor,
            String currency,
            String planName,
            Long priceMinorSnapshot,
            String currencySnapshot,
            BillingInterval billingIntervalSnapshot,
            int billingIntervalCountSnapshot,
            Instant createdAt,
            Instant completedAt,
            String checkoutUrl,
            Map<String, String> checkoutFields
    ) {
        this(
                id,
                merchantTransactionId,
                provider,
                status,
                amountMinor,
                currency,
                planName,
                priceMinorSnapshot,
                currencySnapshot,
                billingIntervalSnapshot,
                billingIntervalCountSnapshot,
                createdAt,
                completedAt,
                checkoutUrl,
                checkoutFields,
                null
        );
    }
}
