package com.autodm.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;

@Service
public class MetaSignedRequestService {

    public record ParsedSignedRequest(String userId, Long issuedAt) {
    }

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec secretKey;
    private final ObjectMapper objectMapper;

    public MetaSignedRequestService(
            @Value("${meta.app-secret}") String appSecret,
            ObjectMapper objectMapper
    ) {
        if (appSecret == null || appSecret.isBlank()) {
            throw new IllegalStateException("Meta App Secret is required");
        }
        this.secretKey = new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
        this.objectMapper = objectMapper;
    }

    public ParsedSignedRequest parseAndVerify(String signedRequest) {
        if (signedRequest == null || signedRequest.isBlank()) {
            throw new IllegalArgumentException("signed_request is required");
        }

        String[] parts = signedRequest.strip().split("\\.", -1);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new IllegalArgumentException("Malformed signed_request");
        }

        byte[] receivedSignature = decodeBase64Url(parts[0], "signature");
        byte[] expectedSignature = computeHmac(parts[1].getBytes(StandardCharsets.UTF_8));
        if (!MessageDigest.isEqual(expectedSignature, receivedSignature)) {
            throw new IllegalArgumentException("Invalid signed_request signature");
        }

        byte[] payloadBytes = decodeBase64Url(parts[1], "payload");
        JsonNode payload;
        try {
            payload = objectMapper.readTree(payloadBytes);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Invalid signed_request JSON payload", ex);
        }

        if (payload == null || !payload.isObject()) {
            throw new IllegalArgumentException("Invalid signed_request JSON object");
        }

        String algorithm = readString(payload, "algorithm");
        if (!"HMAC-SHA256".equalsIgnoreCase(algorithm)) {
            throw new IllegalArgumentException("Unsupported signed_request algorithm");
        }

        String userId = readString(payload, "user_id");
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("signed_request missing user_id");
        }

        Long issuedAt = payload.path("issued_at").isIntegralNumber()
                ? payload.path("issued_at").asLong()
                : null;

        return new ParsedSignedRequest(userId.strip(), issuedAt);
    }

    private byte[] computeHmac(byte[] data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(secretKey);
            return mac.doFinal(data);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to verify signed_request signature", ex);
        }
    }

    private static byte[] decodeBase64Url(String encoded, String label) {
        try {
            String normalized = encoded.replace('+', '-').replace('/', '_');
            return Base64.getUrlDecoder().decode(normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid Base64Url encoding in signed_request " + label, ex);
        }
    }

    private static String readString(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull()) {
            return null;
        }
        if (child.isString()) {
            return child.asString();
        }
        if (child.isIntegralNumber()) {
            return Long.toString(child.asLong());
        }
        return null;
    }
}
