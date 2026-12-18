package com.autodm.gateway;

public class UnsupportedPaymentRequestException extends IllegalArgumentException {

    public UnsupportedPaymentRequestException(String message) {
        super(message);
    }
}
