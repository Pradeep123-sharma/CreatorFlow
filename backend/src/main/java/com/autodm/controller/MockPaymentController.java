package com.autodm.controller;

import com.autodm.config.MockPaymentsEnabledCondition;
import com.autodm.dto.PaymentResponse;
import com.autodm.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/payments/mock")
@RequiredArgsConstructor
@Conditional(MockPaymentsEnabledCondition.class)
public class MockPaymentController {

    private final PaymentService paymentService;

    @PostMapping("/{merchantTransactionId}/success")
    public ResponseEntity<PaymentResponse> simulateSuccess(
            @PathVariable String merchantTransactionId,
            Principal principal
    ) {
        return ok(paymentService.simulateSuccess(principal.getName(), merchantTransactionId));
    }

    @PostMapping("/{merchantTransactionId}/failure")
    public ResponseEntity<PaymentResponse> simulateFailure(
            @PathVariable String merchantTransactionId,
            Principal principal
    ) {
        return ok(paymentService.simulateFailure(principal.getName(), merchantTransactionId));
    }

    @PostMapping("/{merchantTransactionId}/cancel")
    public ResponseEntity<PaymentResponse> simulateCancellation(
            @PathVariable String merchantTransactionId,
            Principal principal
    ) {
        return ok(paymentService.simulateCancellation(principal.getName(), merchantTransactionId));
    }

    private ResponseEntity<PaymentResponse> ok(PaymentResponse response) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }
}
