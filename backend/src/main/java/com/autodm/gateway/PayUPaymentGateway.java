package com.autodm.gateway;

import com.autodm.config.PaymentProperties;
import com.autodm.dto.PaymentGatewayInitiation;
import com.autodm.dto.PaymentGatewayRequest;
import com.autodm.dto.PayuCallbackPayload;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public class PayUPaymentGateway implements PaymentGateway {

    private static final String TEST_CHECKOUT_URL = "https://test.payu.in/_payment";
    private static final String PRODUCTION_CHECKOUT_URL = "https://secure.payu.in/_payment";
    private static final String TEST_VERIFY_URL = "https://test.payu.in/merchant/postservice?form=2";
    private static final String PRODUCTION_VERIFY_URL = "https://info.payu.in/merchant/postservice?form=2";
    private static final Pattern PHONE_NUMBER = Pattern.compile("\\+?[0-9]{7,15}");

    private final RestClient restClient;
    private final PaymentProperties.Payu properties;
    private final ObjectMapper objectMapper;

    public PayUPaymentGateway(
            RestClient restClient,
            PaymentProperties.Payu properties,
            ObjectMapper objectMapper
    ) {
        this.restClient = restClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public void validateCheckout(PaymentGatewayRequest request) {
        validateRequest(request, true);
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.PAYU;
    }

    @Override
    public PayuEnvironment payuEnvironment() {
        return properties == null ? null : properties.getEnvironment();
    }

    @Override
    public boolean isConfigured() {
        return properties != null && isConfigured(properties.getEnvironment());
    }

    public boolean isConfigured(PayuEnvironment targetEnvironment) {
        return properties != null
                && targetEnvironment != null
                && isSafeCredential(properties.merchantKey(targetEnvironment))
                && isSafeCredential(properties.merchantSalt(targetEnvironment))
                && isHttpsUrl(properties.successUrl(targetEnvironment))
                && isHttpsUrl(properties.failureUrl(targetEnvironment))
                && properties.getConnectTimeout() != null
                && !properties.getConnectTimeout().isZero()
                && !properties.getConnectTimeout().isNegative()
                && properties.getReadTimeout() != null
                && !properties.getReadTimeout().isZero()
                && !properties.getReadTimeout().isNegative();
    }

    @Override
    public PaymentGatewayInitiation initiate(PaymentGatewayRequest request) {
        requireConfiguration();
        validateCheckout(request);

        String txnid = request.merchantTransactionId().trim();
        String amount = formatAmount(request.amountMinor());
        String productInfo = request.productInfo().trim();
        String firstName = request.firstName().trim();
        String email = request.email().trim();
        String phone = request.phone().trim();
        String merchantKey = properties.merchantKey();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("key", merchantKey);
        fields.put("txnid", txnid);
        fields.put("amount", amount);
        fields.put("productinfo", productInfo);
        fields.put("firstname", firstName);
        fields.put("email", email);
        fields.put("phone", phone);
        fields.put("surl", properties.successUrl());
        fields.put("furl", properties.failureUrl());
        fields.put("hash", PayuHashGenerator.paymentRequestHash(
                merchantKey,
                txnid,
                amount,
                productInfo,
                firstName,
                email,
                properties.merchantSalt()
        ));

        return new PaymentGatewayInitiation(
                txnid,
                checkoutUrl(),
                Collections.unmodifiableMap(fields)
        );
    }

    @Override
    public PaymentStatus verify(PaymentGatewayRequest request) {
        return verify(request, properties == null ? null : properties.getEnvironment());
    }

    public PaymentStatus verify(PaymentGatewayRequest request, PayuEnvironment targetEnvironment) {
        return verifyDetailed(request, targetEnvironment).status();
    }

    public VerificationOutcome verifyWithRetry(PaymentGatewayRequest request, PayuEnvironment targetEnvironment) {
        int maxAttempts = properties == null ? 1 : Math.max(1, Math.min(properties.getVerifyMaxAttempts(), 5));
        long backoffMs = properties == null || properties.getVerifyRetryBackoff() == null
                ? 0L
                : Math.max(0L, properties.getVerifyRetryBackoff().toMillis());
        IllegalStateException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return verifyDetailed(request, targetEnvironment);
            } catch (IllegalStateException exception) {
                lastFailure = exception;
                if (attempt >= maxAttempts || !isConfigured(
                        targetEnvironment != null ? targetEnvironment : (properties == null ? null : properties.getEnvironment()))) {
                    break;
                }
                if (backoffMs > 0L) {
                    long delayMs = backoffMs * (1L << (attempt - 1));
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw lastFailure;
                    }
                }
            }
        }
        throw lastFailure;
    }

    public VerificationOutcome verifyDetailed(PaymentGatewayRequest request, PayuEnvironment targetEnvironment) {
        PayuEnvironment resolvedEnv = targetEnvironment != null
                ? targetEnvironment
                : (properties == null ? null : properties.getEnvironment());
        requireConfiguration(resolvedEnv);
        validateRequest(request, false);

        String merchantKey = properties.merchantKey(resolvedEnv);
        String merchantSalt = properties.merchantSalt(resolvedEnv);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("key", merchantKey);
        form.add("command", "verify_payment");
        form.add("var1", request.merchantTransactionId());
        form.add("hash", PayuHashGenerator.verifyPaymentHash(
                merchantKey,
                request.merchantTransactionId(),
                merchantSalt
        ));

        String responseBody;
        try {
            responseBody = restClient.post()
                    .uri(verificationUrl(resolvedEnv))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException exception) {
            throw new IllegalStateException("PayU verification request failed");
        }

        return parseVerificationResponse(responseBody, request);
    }

    public boolean matchesMerchantKey(String key, PayuEnvironment targetEnvironment) {
        PayuEnvironment resolvedEnv = targetEnvironment != null
                ? targetEnvironment
                : (properties == null ? null : properties.getEnvironment());
        if (!isConfigured(resolvedEnv) || !hasText(key)) {
            return false;
        }
        String expectedKey = properties.merchantKey(resolvedEnv);
        return java.security.MessageDigest.isEqual(
                expectedKey.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                key.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8)
        );
    }

    public boolean isValidReverseHash(PayuCallbackPayload payload, PayuEnvironment targetEnvironment) {
        PayuEnvironment resolvedEnv = targetEnvironment != null
                ? targetEnvironment
                : (properties == null ? null : properties.getEnvironment());
        if (!isConfigured(resolvedEnv) || payload == null || !hasText(payload.hash())) {
            return false;
        }
        String expectedHash = PayuHashGenerator.paymentResponseHash(
                properties.merchantSalt(resolvedEnv),
                payload.status(),
                payload.udf5(),
                payload.udf4(),
                payload.udf3(),
                payload.udf2(),
                payload.udf1(),
                payload.email(),
                payload.firstname(),
                payload.productinfo(),
                payload.amount(),
                payload.txnid(),
                payload.key(),
                payload.additionalCharges()
        );
        return PayuHashGenerator.matchesConstantTime(expectedHash, payload.hash());
    }

    @Override
    public PaymentStatus cancel(PaymentGatewayRequest request) {
        throw new UnsupportedOperationException("PayU Hosted Checkout cancellation is not supported");
    }

    private VerificationOutcome parseVerificationResponse(String responseBody, PaymentGatewayRequest request) {
        JsonNode response;
        try {
            response = objectMapper.readTree(responseBody);
        } catch (JacksonException | IllegalArgumentException exception) {
            throw new IllegalStateException("PayU verification response was invalid");
        }
        if (response == null) {
            throw new IllegalStateException("PayU verification response was invalid");
        }

        JsonNode details = response.path("transaction_details").path(request.merchantTransactionId());
        if (details.isMissingNode() || "Not Found".equalsIgnoreCase(details.path("status").asString())) {
            if (!"1".equals(response.path("status").toString()) && details.isMissingNode()) {
                throw new IllegalStateException("PayU did not confirm the payment status");
            }
            return new VerificationOutcome(PaymentStatus.PENDING, false);
        }
        if (!"1".equals(response.path("status").toString())) {
            throw new IllegalStateException("PayU did not confirm the payment status");
        }

        if (!request.merchantTransactionId().equals(details.path("txnid").asString())) {
            throw new IllegalStateException("PayU verification transaction did not match");
        }
        String amount = details.path("amt").asString();
        try {
            if (!hasText(amount)
                    || new BigDecimal(amount).compareTo(BigDecimal.valueOf(request.amountMinor(), 2)) != 0) {
                throw new IllegalStateException("PayU verification amount did not match");
            }
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("PayU verification amount did not match");
        }

        String rawStatus = details.path("status").asString().toLowerCase(Locale.ROOT);
        String unmappedStatus = details.path("unmappedstatus").asString("").toLowerCase(Locale.ROOT);
        PaymentStatus status = switch (rawStatus) {
            case "success" -> PaymentStatus.SUCCEEDED;
            case "failure", "failed", "dropped", "bounced" -> PaymentStatus.FAILED;
            case "cancelled", "canceled", "usercancelled", "autocancelled", "expired" -> PaymentStatus.CANCELLED;
            case "pending" -> switch (unmappedStatus) {
                case "dropped", "bounced", "failed" -> PaymentStatus.FAILED;
                case "usercancelled", "cancelled", "canceled", "autocancelled", "expired" -> PaymentStatus.CANCELLED;
                default -> PaymentStatus.PENDING;
            };
            default -> throw new IllegalStateException("PayU returned an unrecognized payment status");
        };
        return new VerificationOutcome(status, true);
    }

    public record VerificationOutcome(PaymentStatus status, boolean knownToGateway) {
    }

    private void validateRequest(PaymentGatewayRequest request, boolean requireCustomerDetails) {
        if (request == null
                || !hasSafeValue(request.merchantTransactionId())
                || request.merchantTransactionId().length() > 25
                || request.amountMinor() == null
                || request.amountMinor() <= 0
                || !"INR".equals(request.currency())) {
            throw new UnsupportedPaymentRequestException(
                    "PayU checkout requires a positive INR amount and valid transaction ID"
            );
        }
        if (requireCustomerDetails
                && (!hasSafeValue(request.productInfo())
                || !hasSafeValue(request.firstName())
                || !hasSafeValue(request.email())
                || !request.email().contains("@")
                || !hasSafeValue(request.phone())
                || !PHONE_NUMBER.matcher(request.phone()).matches())) {
            throw new UnsupportedPaymentRequestException(
                    "PayU checkout requires valid product and customer details"
            );
        }
    }

    private String formatAmount(Long amountMinor) {
        return BigDecimal.valueOf(amountMinor, 2).setScale(2).toPlainString();
    }

    private String checkoutUrl() {
        return properties.getEnvironment() == PayuEnvironment.PRODUCTION
                ? PRODUCTION_CHECKOUT_URL
                : TEST_CHECKOUT_URL;
    }

    private String verificationUrl(PayuEnvironment targetEnvironment) {
        return targetEnvironment == PayuEnvironment.PRODUCTION
                ? PRODUCTION_VERIFY_URL
                : TEST_VERIFY_URL;
    }

    private void requireConfiguration() {
        if (!isConfigured()) {
            throw new IllegalStateException("PayU configuration is incomplete");
        }
    }

    private void requireConfiguration(PayuEnvironment targetEnvironment) {
        if (!isConfigured(targetEnvironment)) {
            throw new IllegalStateException("PayU configuration is incomplete");
        }
    }

    private static boolean hasSafeValue(String value) {
        return hasText(value)
                && value.indexOf('|') < 0
                && value.chars().noneMatch(Character::isISOControl);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean isSafeCredential(String value) {
        return hasText(value)
                && value.equals(value.trim())
                && value.indexOf('|') < 0
                && value.chars().noneMatch(Character::isISOControl);
    }

    private static boolean isHttpsUrl(String value) {
        if (!hasText(value)) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null
                    && uri.getRawUserInfo() == null
                    && uri.getFragment() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
