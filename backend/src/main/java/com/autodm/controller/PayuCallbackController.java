package com.autodm.controller;

import com.autodm.dto.PaymentResponse;
import com.autodm.dto.PayuCallbackPayload;
import com.autodm.enums.PaymentStatus;
import com.autodm.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments/payu")
@RequiredArgsConstructor
public class PayuCallbackController {

    private final PaymentService paymentService;

    @PostMapping(value = "/callback/success", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<PayuCallbackResponse> successCallback(
            @RequestParam MultiValueMap<String, String> form
    ) {
        return handle(toPayload(form), "callback.success");
    }

    @PostMapping(value = "/callback/failure", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<PayuCallbackResponse> failureCallback(
            @RequestParam MultiValueMap<String, String> form
    ) {
        return handle(toPayload(form), "callback.failure");
    }

    @PostMapping(value = "/webhook", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<PayuCallbackResponse> formWebhook(
            @RequestParam MultiValueMap<String, String> form
    ) {
        return handle(toPayload(form), "webhook");
    }

    @PostMapping(value = "/webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PayuCallbackResponse> jsonWebhook(
            @RequestBody(required = false) PayuCallbackPayload payload
    ) {
        return handle(payload, "webhook");
    }

    private ResponseEntity<PayuCallbackResponse> handle(PayuCallbackPayload payload, String source) {
        PaymentResponse result = paymentService.processPayuCallback(payload, source);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new PayuCallbackResponse(result.merchantTransactionId(), result.status(), true));
    }

    private static PayuCallbackPayload toPayload(MultiValueMap<String, String> form) {
        if (form == null) {
            return null;
        }
        return new PayuCallbackPayload(
                form.getFirst("key"),
                form.getFirst("txnid"),
                form.getFirst("amount"),
                form.getFirst("productinfo"),
                form.getFirst("firstname"),
                form.getFirst("email"),
                form.getFirst("status"),
                form.getFirst("hash"),
                form.getFirst("mihpayid"),
                form.getFirst("currency"),
                form.getFirst("additionalCharges"),
                form.getFirst("udf1"),
                form.getFirst("udf2"),
                form.getFirst("udf3"),
                form.getFirst("udf4"),
                form.getFirst("udf5")
        );
    }

    public record PayuCallbackResponse(
            String merchantTransactionId,
            PaymentStatus status,
            boolean verified
    ) {
    }
}
