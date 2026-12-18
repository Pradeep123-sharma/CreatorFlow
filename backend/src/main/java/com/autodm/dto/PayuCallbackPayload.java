package com.autodm.dto;

public record PayuCallbackPayload(
        String key,
        String txnid,
        String amount,
        String productinfo,
        String firstname,
        String email,
        String status,
        String hash,
        String mihpayid,
        String currency,
        String additionalCharges,
        String udf1,
        String udf2,
        String udf3,
        String udf4,
        String udf5
) {
}
