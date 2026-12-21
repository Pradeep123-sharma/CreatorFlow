
package com.autodm.service;

import com.autodm.repository.InstagramAccountRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class InstagramAccessTokenService {

    private final InstagramAccountRepository accountRepository;

    private final EncryptionService encryptionService;

    @Transactional(readOnly = true)
    public String getAccessToken(
            Long userId,
            Long instagramAccountId,
            String igAccountId
    ) {

        if (userId == null || userId <= 0) {

            throw new IllegalArgumentException(
                    "INVALID_USER_ID"
            );
        }

        if (instagramAccountId == null ||
                instagramAccountId <= 0) {

            throw new IllegalArgumentException(
                    "INVALID_ACCOUNT_ID"
            );
        }

        if (igAccountId == null ||
                !igAccountId.matches("[0-9]{1,100}")) {

            throw new IllegalArgumentException(
                    "INVALID_INSTAGRAM_ID"
            );
        }

        var account = accountRepository
                .findByUserIdAndIgUserId(
                        userId,
                        igAccountId
                )
                .orElseThrow(() ->
                        new IllegalStateException(
                                "INSTAGRAM_ACCOUNT_NOT_FOUND"
                        )
                );

        if (!Objects.equals(
                account.getId(),
                instagramAccountId
        )) {

            throw new IllegalStateException(
                    "INSTAGRAM_ACCOUNT_MISMATCH"
            );
        }

        if (account.getUser() != null && account.getUser().isSuspended()) {
            throw new IllegalStateException("ACCOUNT_SUSPENDED");
        }

        if (account.getTokenExpiresAt() != null &&
                !account.getTokenExpiresAt()
                        .isAfter(Instant.now())) {

            throw new IllegalStateException(
                    "ACCESS_TOKEN_EXPIRED"
            );
        }

        String encryptedToken =
                account.getEncryptedAccessToken();

        if (encryptedToken == null ||
                encryptedToken.isBlank()) {

            throw new IllegalStateException(
                    "ACCESS_TOKEN_NOT_AVAILABLE"
            );
        }

        String accessToken;

        try {

            accessToken =
                    encryptionService.decrypt(encryptedToken);

        } catch (RuntimeException exception) {

            throw new IllegalStateException(
                    "ACCESS_TOKEN_DECRYPTION_FAILED"
            );
        }

        if (accessToken == null ||
                accessToken.isBlank()) {

            throw new IllegalStateException(
                    "INVALID_ACCESS_TOKEN"
            );
        }

        return accessToken;
    }
}
