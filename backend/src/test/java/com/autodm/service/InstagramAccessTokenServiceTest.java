package com.autodm.service;

import com.autodm.entity.InstagramAccount;
import com.autodm.repository.InstagramAccountRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InstagramAccessTokenServiceTest {

    private static final Long USER_ID = 1L;

    private static final Long ACCOUNT_ID = 5L;

    private static final String IG_ACCOUNT_ID =
            "17841400000000001";

    private static final String ENCRYPTED_TOKEN =
            "dummy-encrypted-token";

    private static final String ACCESS_TOKEN =
            "dummy-decrypted-token";

    private InstagramAccountRepository accountRepository;

    private EncryptionService encryptionService;

    private InstagramAccessTokenService service;

    private InstagramAccount account;

    @BeforeEach
    void setUp() {

        accountRepository =
                mock(InstagramAccountRepository.class);

        encryptionService =
                mock(EncryptionService.class);

        service = new InstagramAccessTokenService(
                accountRepository,
                encryptionService
        );

        account = new InstagramAccount();

        account.setId(ACCOUNT_ID);
        account.setIgUserId(IG_ACCOUNT_ID);
        account.setEncryptedAccessToken(ENCRYPTED_TOKEN);

        account.setTokenExpiresAt(
                Instant.now().plusSeconds(3600)
        );

        when(accountRepository.findByUserIdAndIgUserId(
                USER_ID,
                IG_ACCOUNT_ID
        )).thenReturn(Optional.of(account));

        when(encryptionService.decrypt(ENCRYPTED_TOKEN))
                .thenReturn(ACCESS_TOKEN);
    }


    @Test
    void shouldRetrieveAndDecryptAccessToken() {

        String token = getToken();

        assertEquals(ACCESS_TOKEN, token);

        verify(accountRepository)
                .findByUserIdAndIgUserId(
                        USER_ID,
                        IG_ACCOUNT_ID
                );

        verify(encryptionService)
                .decrypt(ENCRYPTED_TOKEN);
    }


    @Test
    void shouldAllowTokenWithoutExpiration() {

        account.setTokenExpiresAt(null);

        assertEquals(ACCESS_TOKEN, getToken());
    }


    @Test
    void shouldRejectNullUserId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccessToken(
                        null,
                        ACCOUNT_ID,
                        IG_ACCOUNT_ID
                )
        );

        assertEquals(
                "INVALID_USER_ID",
                exception.getMessage()
        );

        verifyNoInteractions(
                accountRepository,
                encryptionService
        );
    }


    @Test
    void shouldRejectInvalidUserId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccessToken(
                        -1L,
                        ACCOUNT_ID,
                        IG_ACCOUNT_ID
                )
        );

        assertEquals(
                "INVALID_USER_ID",
                exception.getMessage()
        );

        verifyNoInteractions(
                accountRepository,
                encryptionService
        );
    }


    @Test
    void shouldRejectNullAccountId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccessToken(
                        USER_ID,
                        null,
                        IG_ACCOUNT_ID
                )
        );

        assertEquals(
                "INVALID_ACCOUNT_ID",
                exception.getMessage()
        );

        verifyNoInteractions(
                accountRepository,
                encryptionService
        );
    }


    @Test
    void shouldRejectInvalidAccountId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccessToken(
                        USER_ID,
                        0L,
                        IG_ACCOUNT_ID
                )
        );

        assertEquals(
                "INVALID_ACCOUNT_ID",
                exception.getMessage()
        );

        verifyNoInteractions(
                accountRepository,
                encryptionService
        );
    }


    @Test
    void shouldRejectNullInstagramId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccessToken(
                        USER_ID,
                        ACCOUNT_ID,
                        null
                )
        );

        assertEquals(
                "INVALID_INSTAGRAM_ID",
                exception.getMessage()
        );

        verifyNoInteractions(
                accountRepository,
                encryptionService
        );
    }


    @Test
    void shouldRejectInvalidInstagramId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.getAccessToken(
                        USER_ID,
                        ACCOUNT_ID,
                        "invalid-id"
                )
        );

        assertEquals(
                "INVALID_INSTAGRAM_ID",
                exception.getMessage()
        );

        verifyNoInteractions(
                accountRepository,
                encryptionService
        );
    }


    @Test
    void shouldRejectMissingAccount() {

        when(accountRepository.findByUserIdAndIgUserId(
                USER_ID,
                IG_ACCOUNT_ID
        )).thenReturn(Optional.empty());

        assertRejected("INSTAGRAM_ACCOUNT_NOT_FOUND");

        verifyNoInteractions(encryptionService);
    }


    @Test
    void shouldRejectCrossCustomerAccess() {

        Long anotherUserId = 2L;

        when(accountRepository.findByUserIdAndIgUserId(
                anotherUserId,
                IG_ACCOUNT_ID
        )).thenReturn(Optional.empty());

        var exception = assertThrows(
                IllegalStateException.class,
                () -> service.getAccessToken(
                        anotherUserId,
                        ACCOUNT_ID,
                        IG_ACCOUNT_ID
                )
        );

        assertEquals(
                "INSTAGRAM_ACCOUNT_NOT_FOUND",
                exception.getMessage()
        );

        verifyNoInteractions(encryptionService);
    }


    @Test
    void shouldRejectAccountMismatch() {

        account.setId(99L);

        assertRejected("INSTAGRAM_ACCOUNT_MISMATCH");

        verifyNoInteractions(encryptionService);
    }


    @Test
    void shouldRejectExpiredToken() {

        account.setTokenExpiresAt(
                Instant.now().minusSeconds(60)
        );

        assertRejected("ACCESS_TOKEN_EXPIRED");

        verifyNoInteractions(encryptionService);
    }


    @Test
    void shouldRejectMissingEncryptedToken() {

        account.setEncryptedAccessToken(null);

        assertRejected("ACCESS_TOKEN_NOT_AVAILABLE");

        verifyNoInteractions(encryptionService);
    }


    @Test
    void shouldRejectBlankEncryptedToken() {

        account.setEncryptedAccessToken(" ");

        assertRejected("ACCESS_TOKEN_NOT_AVAILABLE");

        verifyNoInteractions(encryptionService);
    }


    @Test
    void shouldHandleDecryptionFailure() {

        when(encryptionService.decrypt(ENCRYPTED_TOKEN))
                .thenThrow(
                        new IllegalStateException(
                                "Decryption failed"
                        )
                );

        assertRejected("ACCESS_TOKEN_DECRYPTION_FAILED");
    }


    @Test
    void shouldRejectNullDecryptedToken() {

        when(encryptionService.decrypt(ENCRYPTED_TOKEN))
                .thenReturn(null);

        assertRejected("INVALID_ACCESS_TOKEN");
    }


    @Test
    void shouldRejectBlankDecryptedToken() {

        when(encryptionService.decrypt(ENCRYPTED_TOKEN))
                .thenReturn(" ");

        assertRejected("INVALID_ACCESS_TOKEN");
    }


    @Test
    void shouldNotExposeSensitiveTokenDetails() {

        when(encryptionService.decrypt(ENCRYPTED_TOKEN))
                .thenThrow(
                        new IllegalStateException(
                                "Sensitive data: " + ENCRYPTED_TOKEN
                        )
                );

        var exception = assertThrows(
                IllegalStateException.class,
                this::getToken
        );

        assertEquals(
                "ACCESS_TOKEN_DECRYPTION_FAILED",
                exception.getMessage()
        );

        assertFalse(
                exception.getMessage()
                        .contains(ENCRYPTED_TOKEN)
        );

        assertNull(exception.getCause());
    }

    private String getToken() {

        return service.getAccessToken(
                USER_ID,
                ACCOUNT_ID,
                IG_ACCOUNT_ID
        );
    }

    private void assertRejected(String expectedReason) {

        var exception = assertThrows(
                IllegalStateException.class,
                this::getToken
        );

        assertEquals(
                expectedReason,
                exception.getMessage()
        );
    }
}
