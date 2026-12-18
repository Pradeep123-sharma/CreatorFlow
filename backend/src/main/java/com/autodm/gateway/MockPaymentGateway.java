package com.autodm.gateway;

import com.autodm.dto.PaymentGatewayInitiation;
import com.autodm.dto.PaymentGatewayRequest;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;

public class MockPaymentGateway implements PaymentGateway {

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.MOCK;
    }

    @Override
    public PaymentGatewayInitiation initiate(PaymentGatewayRequest request) {
        return new PaymentGatewayInitiation("mock-" + request.merchantTransactionId());
    }

    @Override
    public PaymentStatus verify(PaymentGatewayRequest request) {
        return request.status();
    }

    @Override
    public PaymentStatus cancel(PaymentGatewayRequest request) {
        return PaymentStatus.CANCELLED;
    }

    public PaymentStatus simulateSuccess() {
        return PaymentStatus.SUCCEEDED;
    }

    public PaymentStatus simulateFailure() {
        return PaymentStatus.FAILED;
    }
}
