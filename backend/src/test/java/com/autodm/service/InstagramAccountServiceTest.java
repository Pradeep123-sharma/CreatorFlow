package com.autodm.service;

import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;
import com.autodm.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class InstagramAccountServiceTest {

    @Autowired
    private InstagramAccountService accountService;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EncryptionService encryptionService;

    @Test
    void shouldSaveEncryptedTokenAndDisconnect() {

        String email = "integration-test@example.com";
        String igUserId = "999999999999";
        String originalToken = "dummy_instagram_token";

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash("unused-test-password");
        userRepository.save(user);

        accountService.saveAccount(
                email,
                igUserId,
                "autodm_test_account",
                originalToken,
                Instant.now().plus(60, ChronoUnit.DAYS)
        );

        accountRepository.flush();

        var account = accountRepository
                .findByIgUserId(igUserId)
                .orElseThrow();

        assertEquals("autodm_test_account",
                account.getUsername());

        assertNotEquals(originalToken,
                account.getEncryptedAccessToken());

        assertEquals(originalToken,
                encryptionService.decrypt(
                        account.getEncryptedAccessToken()));

        assertEquals(1,
                accountService.getAccounts(email).size());

        accountService.disconnect(email);
        accountRepository.flush();

        assertTrue(
                accountService.getAccounts(email).isEmpty());

        assertTrue(
                accountRepository.findByIgUserId(igUserId).isEmpty());
    }
}