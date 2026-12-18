package com.autodm.gateway;

import com.autodm.dto.PaymentGatewayInitiation;
import com.autodm.dto.PaymentGatewayRequest;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;

public interface PaymentGateway {

    PaymentProvider provider();

    default PayuEnvironment payuEnvironment() {
        return null;
    }

    default boolean isConfigured() {
        return true;
    }

    default void validateCheckout(PaymentGatewayRequest request) {
    }

    PaymentGatewayInitiation initiate(PaymentGatewayRequest request);

    PaymentStatus verify(PaymentGatewayRequest request);

    PaymentStatus cancel(PaymentGatewayRequest request);
}
