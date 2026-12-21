package com.autodm.gateway;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

public final class PayuHashGenerator {

    private PayuHashGenerator() {
    }

    public static String paymentRequestHash(
            String key,
            String transactionId,
            String amount,
            String productInfo,
            String firstName,
            String email,
            String salt
    ) {
        return paymentRequestHash(key, transactionId, amount, productInfo, firstName, email, "", "", "", "", "", salt);
    }

    public static String paymentRequestHash(
            String key,
            String transactionId,
            String amount,
            String productInfo,
            String firstName,
            String email,
            String udf1,
            String udf2,
            String udf3,
            String udf4,
            String udf5,
            String salt
    ) {
        List<String> fields = new ArrayList<>();
        fields.add(nullToEmpty(key));
        fields.add(nullToEmpty(transactionId));
        fields.add(nullToEmpty(amount));
        fields.add(nullToEmpty(productInfo));
        fields.add(nullToEmpty(firstName));
        fields.add(nullToEmpty(email));
        fields.add(nullToEmpty(udf1));
        fields.add(nullToEmpty(udf2));
        fields.add(nullToEmpty(udf3));
        fields.add(nullToEmpty(udf4));
        fields.add(nullToEmpty(udf5));
        for (int index = 0; index < 5; index++) {
            fields.add("");
        }
        fields.add(nullToEmpty(salt));
        return sha512(String.join("|", fields));
    }

    public static String verifyPaymentHash(String key, String transactionId, String salt) {
        return sha512(String.join("|", key, "verify_payment", transactionId, salt));
    }

    public static String paymentResponseHash(
            String salt,
            String status,
            String udf5,
            String udf4,
            String udf3,
            String udf2,
            String udf1,
            String email,
            String firstName,
            String productInfo,
            String amount,
            String transactionId,
            String key,
            String additionalCharges
    ) {
        List<String> fields = new ArrayList<>();
        if (additionalCharges != null && !additionalCharges.isBlank()) {
            fields.add(additionalCharges);
        }
        fields.add(nullToEmpty(salt));
        fields.add(nullToEmpty(status));
        for (int index = 0; index < 5; index++) {
            fields.add("");
        }
        fields.add(nullToEmpty(udf5));
        fields.add(nullToEmpty(udf4));
        fields.add(nullToEmpty(udf3));
        fields.add(nullToEmpty(udf2));
        fields.add(nullToEmpty(udf1));
        fields.add(nullToEmpty(email));
        fields.add(nullToEmpty(firstName));
        fields.add(nullToEmpty(productInfo));
        fields.add(nullToEmpty(amount));
        fields.add(nullToEmpty(transactionId));
        fields.add(nullToEmpty(key));
        return sha512(String.join("|", fields));
    }

    public static boolean matchesConstantTime(String expectedHex, String actualHex) {
        if (expectedHex == null || actualHex == null) {
            return false;
        }
        String normalizedActual = actualHex.trim().toLowerCase(Locale.ROOT);
        return MessageDigest.isEqual(
                expectedHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
                normalizedActual.getBytes(StandardCharsets.US_ASCII)
        );
    }

    public static String sha256(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(nullToEmpty(input).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String sha512(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-512")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-512 is unavailable", exception);
        }
    }
}
