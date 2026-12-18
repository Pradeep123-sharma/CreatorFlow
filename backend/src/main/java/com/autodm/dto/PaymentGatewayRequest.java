package com.autodm.dto;

import com.autodm.enums.PaymentStatus;

public record PaymentGatewayRequest(
        String merchantTransactionId,
        Long amountMinor,
        String currency,
        PaymentStatus status,
        String productInfo,
        String firstName,
        String email,
        String phone
) {

    public PaymentGatewayRequest(
            String merchantTransactionId,
            Long amountMinor,
            String currency,
            PaymentStatus status
    ) {
        this(merchantTransactionId, amountMinor, currency, status, null, null, null, null);
    }
}
