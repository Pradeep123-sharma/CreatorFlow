package com.autodm.dto;

import java.util.Map;

public record PaymentGatewayInitiation(
        String providerTransactionReference,
        String checkoutUrl,
        Map<String, String> checkoutFields
) {

    public PaymentGatewayInitiation(String providerTransactionReference) {
        this(providerTransactionReference, null, Map.of());
    }
}
