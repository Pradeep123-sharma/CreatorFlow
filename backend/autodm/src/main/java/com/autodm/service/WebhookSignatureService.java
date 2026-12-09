
package com.autodm.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
public class WebhookSignatureService {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String PREFIX = "sha256=";

    private final SecretKeySpec secretKey;

    public WebhookSignatureService(
            @Value("${meta.app-secret}") String appSecret) {

        if (appSecret == null || appSecret.isBlank()) {
            throw new IllegalStateException(
                    "Meta App Secret is required"
            );
        }

        this.secretKey = new SecretKeySpec(
                appSecret.getBytes(StandardCharsets.UTF_8),
                ALGORITHM
        );
    }

    public boolean isValidSignature(
            byte[] payload,
            String signatureHeader) {

        if (payload == null
                || signatureHeader == null
                || !signatureHeader.startsWith(PREFIX)
                || signatureHeader.length() != 71) {

            return false;
        }

        byte[] receivedSignature;

        try {
            receivedSignature = HexFormat.of().parseHex(
                    signatureHeader.substring(PREFIX.length())
            );
        } catch (IllegalArgumentException ex) {
            return false;
        }

        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(secretKey);

            byte[] expectedSignature = mac.doFinal(payload);

            return MessageDigest.isEqual(
                    expectedSignature,
                    receivedSignature
            );

        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(
                    "Webhook signature verification failed",
                    ex
            );
        }
    }
}
