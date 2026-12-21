package com.autodm.controller;

import com.autodm.dto.PaymentResponse;
import com.autodm.dto.PayuCallbackPayload;
import com.autodm.enums.PaymentStatus;
import com.autodm.service.PaymentService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/payments/payu")
public class PayuCallbackController {

    private final PaymentService paymentService;
    private final String frontendUrl;

    public PayuCallbackController(
            PaymentService paymentService,
            @Value("${app.frontend-url:}") String frontendUrl
    ) {
        this.paymentService = paymentService;
        this.frontendUrl = normalizeFrontendUrl(frontendUrl);
    }

    @PostMapping(value = "/callback/success", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Void> successCallback(
            @RequestParam MultiValueMap<String, String> form
    ) {
        return handleRedirect(toPayload(form), "callback.success");
    }

    @PostMapping(value = "/callback/failure", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Void> failureCallback(
            @RequestParam MultiValueMap<String, String> form
    ) {
        return handleRedirect(toPayload(form), "callback.failure");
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

    private ResponseEntity<Void> handleRedirect(PayuCallbackPayload payload, String source) {
        PaymentResponse result = paymentService.processPayuCallback(payload, source);
        String basePath = frontendUrl.isBlank() ? "/plans" : frontendUrl + "/plans";
        URI location = UriComponentsBuilder.fromUriString(basePath)
                .queryParam("txnid", result.merchantTransactionId())
                .build(true)
                .toUri();
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .cacheControl(CacheControl.noStore())
                .location(location)
                .build();
    }

    private ResponseEntity<PayuCallbackResponse> handle(PayuCallbackPayload payload, String source) {
        PaymentResponse result = paymentService.processPayuCallback(payload, source);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new PayuCallbackResponse(result.merchantTransactionId(), result.status(), true));
    }

    private static String normalizeFrontendUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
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
