package com.autodm.controller;

import com.autodm.TestDatabaseGuard;
import com.autodm.TestPlanHelper;
import com.autodm.entity.AccountDeletionStatus;
import com.autodm.entity.AuthActionToken;
import com.autodm.entity.AuthActionTokenType;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSession;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.AuthActionTokenRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSessionRepository;
import com.autodm.repository.UserSubscriptionRepository;
import com.autodm.service.AccountSettingsService;
import com.autodm.service.InstagramAccountService;
import com.autodm.service.SubscriptionService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class AccountSettingsControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthActionTokenRepository tokenRepository;

    @Autowired
    private UserSessionRepository sessionRepository;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private InstagramAccountService instagramAccountService;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private PlanEntitlementRepository entitlementRepository;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private PaymentTransactionRepository paymentRepository;

    @Autowired
    private AccountSettingsService accountSettingsService;

    private MockMvc mockMvc;
    private String emailA;
    private String emailB;
    private User userA;
    private User userB;

    @BeforeEach
    void setUp() throws SQLException {
        TestDatabaseGuard.assertTestDatabase(dataSource);
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        emailA = "settings-a-" + UUID.randomUUID() + "@example.com";
        emailB = "settings-b-" + UUID.randomUUID() + "@example.com";

        userA = userRepository.saveAndFlush(User.builder()
                .email(emailA)
                .fullName("Creator One")
                .passwordHash(passwordEncoder.encode("StrongPass123!"))
                .emailVerified(true)
                .emailVerifiedAt(Instant.now())
                .build());

        userB = userRepository.saveAndFlush(User.builder()
                .email(emailB)
                .fullName("Creator Two")
                .passwordHash(passwordEncoder.encode("OtherPass123!"))
                .emailVerified(true)
                .emailVerifiedAt(Instant.now())
                .build());
    }

    @Test
    @Transactional
    void rejectsUnauthenticatedAndMissingCsrfRequests() throws Exception {
        mockMvc.perform(get("/api/account/profile").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/account/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass123!\",\"newPassword\":\"NewPass1234!\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/account/delete")
                        .with(user(emailA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass123!\",\"confirmation\":\"DELETE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional
    void updatesProfileFullName() throws Exception {
        mockMvc.perform(get("/api/account/profile").with(user(emailA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(emailA))
                .andExpect(jsonPath("$.fullName").value("Creator One"))
                .andExpect(jsonPath("$.emailVerified").value(true));

        mockMvc.perform(put("/api/account/profile")
                        .with(user(emailA))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"  Abhay   Pratap  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Abhay Pratap"));
    }

    @Test
    @Transactional
    void emailChangePreventsDuplicatesAndRequiresPasswordAndToken() throws Exception {
        // Duplicate email rejected
        mockMvc.perform(post("/api/account/email/change")
                        .with(user(emailA))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"newEmail":"%s","currentPassword":"StrongPass123!"}
                                """.formatted(emailB)))
                .andExpect(status().isConflict());

        // Wrong password rejected
        String targetEmail = "updated-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/api/account/email/change")
                        .with(user(emailA))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"newEmail":"%s","currentPassword":"WrongPassword!"}
                                """.formatted(targetEmail)))
                .andExpect(status().isForbidden());

        // Valid request sets pendingEmail and issues EMAIL_CHANGE token
        long beforeVersion = userA.getSessionVersion();
        mockMvc.perform(post("/api/account/email/change")
                        .with(user(emailA))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"newEmail":"%s","currentPassword":"StrongPass123!"}
                                """.formatted(targetEmail)))
                .andExpect(status().isOk());

        User reloaded = userRepository.findById(userA.getId()).orElseThrow();
        assertEquals(targetEmail, reloaded.getPendingEmail());
        assertFalse(tokenRepository.findAll().stream()
                .filter(t -> t.getUser().getId().equals(userA.getId()) && t.getTokenType() == AuthActionTokenType.EMAIL_CHANGE)
                .findFirst()
                .isEmpty());

        // Service-level confirmation updates email and revokes sessions
        String rawToken = "confirm-token-" + UUID.randomUUID();
        byte[] hashBytes = java.security.MessageDigest.getInstance("SHA-256")
                .digest(rawToken.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String tokenHash = java.util.HexFormat.of().formatHex(hashBytes);
        tokenRepository.saveAndFlush(AuthActionToken.builder()
                .user(reloaded)
                .tokenType(AuthActionTokenType.EMAIL_CHANGE)
                .tokenHash(tokenHash)
                .expiresAt(Instant.now().plusSeconds(600))
                .createdAt(Instant.now())
                .build());

        mockMvc.perform(post("/api/account/email/confirm")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(rawToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));

        User afterConfirm = userRepository.findById(userA.getId()).orElseThrow();
        assertEquals(targetEmail, afterConfirm.getEmail());
        assertNull(afterConfirm.getPendingEmail());
        assertTrue(afterConfirm.getSessionVersion() > beforeVersion);

        // Single-use enforcement: replaying the same token must fail
        mockMvc.perform(post("/api/account/email/confirm")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(rawToken)))
                .andExpect(status().isBadRequest());

        // Expired token must fail
        String expiredRawToken = "expired-token-" + UUID.randomUUID();
        byte[] expiredHashBytes = java.security.MessageDigest.getInstance("SHA-256")
                .digest(expiredRawToken.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        tokenRepository.saveAndFlush(AuthActionToken.builder()
                .user(afterConfirm)
                .tokenType(AuthActionTokenType.EMAIL_CHANGE)
                .tokenHash(java.util.HexFormat.of().formatHex(expiredHashBytes))
                .expiresAt(Instant.now().minusSeconds(60))
                .createdAt(Instant.now().minusSeconds(120))
                .build());
        mockMvc.perform(post("/api/account/email/confirm")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(expiredRawToken)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void passwordChangeInvalidatesSessions() throws Exception {
        long initialVersion = userA.getSessionVersion();
        mockMvc.perform(post("/api/account/password")
                        .with(user(emailA))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass123!\",\"newPassword\":\"BrandNewPass456!\"}"))
                .andExpect(status().isOk());

        User updated = userRepository.findById(userA.getId()).orElseThrow();
        assertTrue(passwordEncoder.matches("BrandNewPass456!", updated.getPasswordHash()));
        assertTrue(updated.getSessionVersion() > initialVersion);
    }

    @Test
    @Transactional
    void activeSessionIdorAndLogoutAllDevices() throws Exception {
        UserSession sessionB = sessionRepository.saveAndFlush(UserSession.builder()
                .user(userB)
                .sessionIdHash("hash-b-" + UUID.randomUUID())
                .sessionVersion(userB.getSessionVersion())
                .userAgent("Mozilla/5.0")
                .ipAddress("127.0.0.1")
                .createdAt(Instant.now())
                .lastActiveAt(Instant.now())
                .build());

        // User A cannot revoke User B's session
        mockMvc.perform(delete("/api/account/sessions/" + sessionB.getId())
                        .with(user(emailA))
                        .with(csrf()))
                .andExpect(status().isNotFound());

        long beforeVersion = userA.getSessionVersion();
        mockMvc.perform(post("/api/account/sessions/logout-all")
                        .with(user(emailA))
                        .with(csrf()))
                .andExpect(status().isOk());

        User reloaded = userRepository.findById(userA.getId()).orElseThrow();
        assertTrue(reloaded.getSessionVersion() > beforeVersion);
    }

    @Test
    void accountDeletionPreservesPaymentsPreventsDuplicatesAndBlocksDelayedCallbacks() throws Exception {
        TestPlanHelper.grantFullTestPlan(planRepository, entitlementRepository, subscriptionService, userA.getId());
        instagramAccountService.saveAccount(emailA, "ig-" + UUID.randomUUID(), "creator_handle", "secret-token", null);
        accountRepository.flush();

        SubscriptionPlan plan = planRepository.findAll().stream().findFirst().orElseThrow();
        PaymentTransaction payment = paymentRepository.saveAndFlush(PaymentTransaction.builder()
                .merchantTransactionId("TXN-" + UUID.randomUUID())
                .idempotencyKey("IDEMP-" + UUID.randomUUID())
                .user(userA)
                .plan(plan)
                .planNameSnapshot(plan.getName())
                .provider(PaymentProvider.PAYU)
                .amountMinor(19900L)
                .currency("INR")
                .priceMinorSnapshot(19900L)
                .currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH)
                .billingIntervalCountSnapshot(1)
                .status(PaymentStatus.SUCCEEDED)
                .completedAt(Instant.now())
                .build());

        // Missing DELETE confirmation rejected
        mockMvc.perform(post("/api/account/delete")
                        .with(user(emailA))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass123!\",\"confirmation\":\"NOPE\"}"))
                .andExpect(status().isBadRequest());

        // Valid permanent deletion
        mockMvc.perform(post("/api/account/delete")
                        .with(user(emailA))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPass123!\",\"confirmation\":\"DELETE\"}"))
                .andExpect(status().isOk());

        User deletedUser = userRepository.findById(userA.getId()).orElseThrow();
        assertTrue(deletedUser.isDeleted());
        assertTrue(deletedUser.isSuspended());
        assertEquals(AccountDeletionStatus.COMPLETED, deletedUser.getDeletionStatus());
        assertNotEquals(emailA, deletedUser.getEmail());
        assertNull(deletedUser.getFullName());
        assertTrue(accountRepository.findAllByUserId(userA.getId()).isEmpty());
        assertTrue(subscriptionRepository.findAllByUser_IdOrderByCreatedAtDesc(userA.getId()).stream()
                .allMatch(sub -> sub.getStatus() == SubscriptionStatus.CANCELED
                        || sub.getStatus() == SubscriptionStatus.EXPIRED));

        // Payment record preserved
        assertTrue(paymentRepository.findById(payment.getId()).isPresent());

        // Duplicate deletion attempt blocked
        ResponseStatusException dupEx = assertThrows(
                ResponseStatusException.class,
                () -> accountSettingsService.deleteAccount(
                        deletedUser.getEmail(),
                        new com.autodm.dto.DeleteAccountRequest("anything", "DELETE"),
                        null
                )
        );
        assertEquals(HttpStatus.CONFLICT, dupEx.getStatusCode());

        // Delayed payment callback cannot reactivate deleted user's subscription
        ResponseStatusException callbackEx = assertThrows(
                ResponseStatusException.class,
                () -> subscriptionService.activateFromVerifiedPayment(payment.getId(), userA.getId())
        );
        assertEquals(HttpStatus.CONFLICT, callbackEx.getStatusCode());

        // Deleted user cannot reconnect Instagram
        ResponseStatusException reconnectEx = assertThrows(
                ResponseStatusException.class,
                () -> instagramAccountService.saveAccount(
                        deletedUser.getEmail(),
                        "ig-new-" + UUID.randomUUID(),
                        "blocked_handle",
                        "tok",
                        null
                )
        );
        assertEquals(HttpStatus.FORBIDDEN, reconnectEx.getStatusCode());
    }
}
