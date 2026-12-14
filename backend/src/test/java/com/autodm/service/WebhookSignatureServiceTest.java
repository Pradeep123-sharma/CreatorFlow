
package com.autodm.service;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class WebhookSignatureServiceTest {

    private static final String APP_SECRET =
            "dummy-test-app-secret";

    private final WebhookSignatureService signatureService =
            new WebhookSignatureService(APP_SECRET);

    private final byte[] payload =
            "{\"object\":\"instagram\"}"
                    .getBytes(StandardCharsets.UTF_8);

    private String generateSignature(byte[] body)
            throws Exception {

        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(
                APP_SECRET.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        ));

        return "sha256=" +
                HexFormat.of().formatHex(mac.doFinal(body));
    }

    @Test
    void shouldAcceptValidSignature() throws Exception {

        assertTrue(signatureService.isValidSignature(
                payload,
                generateSignature(payload)
        ));
    }

    @Test
    void shouldRejectInvalidSignature() {

        assertFalse(signatureService.isValidSignature(
                payload,
                "sha256=" + "0".repeat(64)
        ));
    }

    @Test
    void shouldRejectMissingSignature() {

        assertFalse(signatureService.isValidSignature(
                payload,
                null
        ));
    }

    @Test
    void shouldRejectMalformedSignature() {

        assertFalse(signatureService.isValidSignature(
                payload,
                "sha256=invalid"
        ));
    }

    @Test
    void shouldRejectTamperedPayload() throws Exception {

        String signature = generateSignature(payload);

        byte[] modifiedPayload =
                "{\"object\":\"modified\"}"
                        .getBytes(StandardCharsets.UTF_8);

        assertFalse(signatureService.isValidSignature(
                modifiedPayload,
                signature
        ));
    }

    @Test
    void shouldRejectWrongAppSecret() throws Exception {

        WebhookSignatureService wrongService =
                new WebhookSignatureService("wrong-secret");

        assertFalse(wrongService.isValidSignature(
                payload,
                generateSignature(payload)
        ));
    }

    @Test
    void shouldRejectNullPayload() {

        assertFalse(signatureService.isValidSignature(
                null,
                "sha256=" + "0".repeat(64)
        ));
    }

    @Test
    void shouldRejectInvalidHexSignature() {

        assertFalse(signatureService.isValidSignature(
                payload,
                "sha256=" + "z".repeat(64)
        ));
    }

    @Test
    void shouldRejectInvalidPrefix() {

        assertFalse(signatureService.isValidSignature(
                payload,
                "sha1=" + "0".repeat(64)
        ));
    }
}
