package com.autodm.service;

import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;
import org.springframework.test.context.ActiveProfiles;
import javax.sql.DataSource;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;


@SpringBootTest
@ActiveProfiles("test")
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

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private PlanEntitlementRepository entitlementRepository;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void verifyTestDatabase() throws SQLException {

        try (var connection = dataSource.getConnection()) {

            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Tests must run only on auto_dm_test or auto_dm_test_isolated database"
            );
        }
    }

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

    @Test
    void shouldSupportMultipleAccountsPerUserAndDisconnectSingleAccount() {
        String email = "multi-ig-test@example.com";

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash("unused-test-password");
        user = userRepository.saveAndFlush(user);

        SubscriptionPlan plan = planRepository.saveAndFlush(SubscriptionPlan.builder()
                .name("multi-ig-plan-" + java.util.UUID.randomUUID())
                .priceMinor(1999L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build());
        entitlementRepository.saveAndFlush(PlanEntitlement.builder()
                .plan(plan)
                .entitlementKey(PlanFeatureKey.INSTAGRAM_ACCOUNTS.key())
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(2L)
                .build());
        subscriptionService.assignPublishedPlan(user.getId(), plan.getId());

        accountService.saveAccount(email, "ig-acc-1", "creator_one", "token_1", Instant.now().plus(60, ChronoUnit.DAYS));
        accountService.saveAccount(email, "ig-acc-2", "creator_two", "token_2", Instant.now().plus(60, ChronoUnit.DAYS));
        accountRepository.flush();

        var accounts = accountService.getAccounts(email);
        assertEquals(2, accounts.size());

        Long firstAccountId = accounts.stream()
                .filter(a -> "ig-acc-1".equals(a.getIgUserId()))
                .findFirst()
                .orElseThrow()
                .getId();

        accountService.disconnect(email, firstAccountId);
        accountRepository.flush();

        var remaining = accountService.getAccounts(email);
        assertEquals(1, remaining.size());
        assertEquals("creator_two", remaining.get(0).getUsername());
    }
}