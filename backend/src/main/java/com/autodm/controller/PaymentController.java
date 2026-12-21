package com.autodm.controller;

import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.CheckoutResult;
import com.autodm.dto.PagedResponse;
import com.autodm.dto.PaymentResponse;
import com.autodm.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/checkout")
    public ResponseEntity<PaymentResponse> createCheckout(
            @Valid @RequestBody CheckoutRequest request,
            Principal principal
    ) {
        CheckoutResult result = paymentService.createCheckout(principal.getName(), request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .body(result.payment());
    }

    @GetMapping("/pending")
    public ResponseEntity<PaymentResponse> getPendingCheckout(Principal principal) {
        return paymentService.getPendingCheckout(principal.getName())
                .map(payment -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .body(payment))
                .orElseGet(() -> ResponseEntity.noContent()
                        .cacheControl(CacheControl.noStore())
                        .build());
    }

    @GetMapping("/history")
    public ResponseEntity<PagedResponse<PaymentResponse>> getPaymentHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Principal principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(paymentService.getPaymentHistory(principal.getName(), page, size));
    }

    @PostMapping("/{merchantTransactionId}/cancel")
    public ResponseEntity<PaymentResponse> cancelPendingCheckout(
            @PathVariable String merchantTransactionId,
            Principal principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(paymentService.cancelPendingCheckout(principal.getName(), merchantTransactionId));
    }

    @GetMapping("/{merchantTransactionId}")
    public ResponseEntity<PaymentResponse> getPaymentStatus(
            @PathVariable String merchantTransactionId,
            Principal principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(paymentService.getPaymentStatus(principal.getName(), merchantTransactionId));
    }
}
