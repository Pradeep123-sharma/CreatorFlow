package com.autodm.service;

import org.junit.jupiter.api.Test;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class EncryptionServiceTest {

    private final String key = Base64.getEncoder()
            .encodeToString(new byte[32]);

    private final EncryptionService service =
            new EncryptionService(key);

    @Test
    void shouldEncryptAndDecryptToken() {

        String original = "dummy_instagram_token";

        String encrypted = service.encrypt(original);

        assertNotEquals(original, encrypted);

        assertEquals(original, service.decrypt(encrypted));
    }

    @Test
    void shouldGenerateDifferentCiphertext() {

        String token = "dummy_instagram_token";

        assertNotEquals(
                service.encrypt(token),
                service.encrypt(token)
        );
    }

    @Test
    void shouldRejectInvalidCiphertext() {

        assertThrows(
                IllegalStateException.class,
                () -> service.decrypt("invalid_token")
        );
    }


    @Test
    void shouldRejectTamperedCiphertext() {

        String encrypted = service.encrypt("dummy_token");

        byte[] decoded = Base64.getDecoder()
                .decode(encrypted);

        decoded[decoded.length - 1] ^= 1;

        String tampered = Base64.getEncoder()
                .encodeToString(decoded);

        assertThrows(
                IllegalStateException.class,
                () -> service.decrypt(tampered)
        );
    }

    @Test
    void shouldRejectInvalidKeyLength() {

        String invalidKey = Base64.getEncoder()
                .encodeToString(new byte[16]);

        assertThrows(
                IllegalArgumentException.class,
                () -> new EncryptionService(invalidKey)
        );
    }

    @Test
    void shouldRejectWrongDecryptionKey() {

        String encrypted = service.encrypt("dummy_token");

        byte[] wrongKey = new byte[32];
        wrongKey[0] = 1;

        EncryptionService wrongService =
                new EncryptionService(
                        Base64.getEncoder()
                                .encodeToString(wrongKey)
                );

        assertThrows(
                IllegalStateException.class,
                () -> wrongService.decrypt(encrypted)
        );
    }

}