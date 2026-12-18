package com.autodm.dto;

public record CheckoutResult(PaymentResponse payment, boolean created) {
}
