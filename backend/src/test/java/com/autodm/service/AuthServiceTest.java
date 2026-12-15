package com.autodm.service;

import com.autodm.dto.RegisterRequest;
import com.autodm.entity.AuthActionToken;
import com.autodm.entity.AuthActionTokenType;
import com.autodm.entity.User;
import com.autodm.repository.AuthActionTokenRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AuthServiceTest {

    private UserRepository userRepository;
    private AuthActionTokenRepository tokenRepository;
    private PasswordEncoder passwordEncoder;
    private EmailTemplateService emailTemplateService;
    private MockRestServiceServer resendServer;
    private TransactionalEmailService emailService;
    private Clock clock;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        tokenRepository = mock(AuthActionTokenRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        emailTemplateService = new EmailTemplateService("");

        RestClient.Builder builder = RestClient.builder();
        resendServer = MockRestServiceServer.bindTo(builder).build();
        emailService = new TransactionalEmailService(
                true,
                "resend",
                "Influexa <noreply@influexa.test>",
                "re_test_key",
                "https://api.resend.test",
                builder.build(),
                null
        );
        clock = Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);

        authService = new AuthService(
                userRepository,
                tokenRepository,
                passwordEncoder,
                emailService,
                emailTemplateService,
                null,
                clock,
                true,
                1440,
                30,
                60
        );
    }

    @Test
    void shouldRegisterUserStoreHashedTokenAndSendVerificationViaResend() {
        AtomicReference<AuthActionToken> savedTokenRef = new AtomicReference<>();
        AtomicReference<User> savedUserRef = new AtomicReference<>();

        when(userRepository.existsByEmail("creator@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            savedUserRef.set(u);
            return u;
        });
        when(tokenRepository.save(any(AuthActionToken.class))).thenAnswer(inv -> {
            AuthActionToken t = inv.getArgument(0);
            t.setId(100L);
            savedTokenRef.set(t);
            return t;
        });

        AtomicReference<String> sentPayload = new AtomicReference<>();
        resendServer.expect(requestTo("https://api.resend.test/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(request -> sentPayload.set(request.getBody().toString()))
                .andRespond(withSuccess("{\"id\":\"email_verify_1\"}", MediaType.APPLICATION_JSON));

        AuthService.RegisterResult result = authService.register(
                new RegisterRequest(" Creator@Example.com ", "StrongPassword123!"),
                "https://platter-avatar-composure.ngrok-free.dev"
        );

        assertTrue(result.verificationRequired());
        assertTrue(result.emailSent());
        resendServer.verify();

        User savedUser = savedUserRef.get();
        assertNotNull(savedUser);
        assertEquals("creator@example.com", savedUser.getEmail());
        assertFalse(savedUser.isEmailVerified());

        AuthActionToken savedToken = savedTokenRef.get();
        assertNotNull(savedToken);
        assertEquals(AuthActionTokenType.EMAIL_VERIFICATION, savedToken.getTokenType());
        assertEquals(64, savedToken.getTokenHash().length());
        assertFalse(sentPayload.get().contains(savedToken.getTokenHash()),
                "Email should contain raw token, not stored hash");
        assertTrue(sentPayload.get().contains("https://platter-avatar-composure.ngrok-free.dev/verify-email?token="));
    }

    @Test
    void shouldVerifyEmailAndRejectInvalidOrExpiredTokens() {
        User user = User.builder()
                .id(7L)
                .email("creator@example.com")
                .passwordHash(passwordEncoder.encode("StrongPassword123!"))
                .emailVerified(false)
                .build();

        String rawToken = "sample-raw-token";
        String tokenHash = AuthService.sha256Hex(rawToken);
        AuthActionToken token = AuthActionToken.builder()
                .id(55L)
                .user(user)
                .tokenType(AuthActionTokenType.EMAIL_VERIFICATION)
                .tokenHash(tokenHash)
                .expiresAt(clock.instant().plusSeconds(3600))
                .createdAt(clock.instant())
                .build();

        when(tokenRepository.findByTokenHashAndTokenType(tokenHash, AuthActionTokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.of(token));
        when(tokenRepository.markAsUsedIfValid(eq(55L), any(Instant.class))).thenReturn(1);

        AuthService.VerifyEmailResult verifyResult = authService.verifyEmail(rawToken);
        assertTrue(verifyResult.verified());
        assertTrue(user.isEmailVerified());
        assertNotNull(user.getEmailVerifiedAt());
        verify(userRepository).save(user);
        verify(tokenRepository).invalidateActiveTokens(eq(7L), eq(AuthActionTokenType.EMAIL_VERIFICATION), any());

        when(tokenRepository.findByTokenHashAndTokenType(any(), eq(AuthActionTokenType.EMAIL_VERIFICATION)))
                .thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> authService.verifyEmail("unknown-token"));
    }

    @Test
    void shouldSendPasswordResetViaResendAndResetPassword() {
        User user = User.builder()
                .id(9L)
                .email("creator@example.com")
                .passwordHash(passwordEncoder.encode("OldPassword123!"))
                .emailVerified(false)
                .build();

        AtomicReference<AuthActionToken> savedResetToken = new AtomicReference<>();
        AtomicLong seq = new AtomicLong(200);
        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(user));
        when(tokenRepository.findTopByUserIdAndTokenTypeOrderByIdDesc(9L, AuthActionTokenType.PASSWORD_RESET))
                .thenReturn(Optional.empty());
        when(tokenRepository.save(any(AuthActionToken.class))).thenAnswer(inv -> {
            AuthActionToken t = inv.getArgument(0);
            t.setId(seq.incrementAndGet());
            savedResetToken.set(t);
            return t;
        });

        AtomicReference<String> bodyRef = new AtomicReference<>();
        resendServer.expect(requestTo("https://api.resend.test/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(request -> bodyRef.set(request.getBody().toString()))
                .andRespond(withSuccess("{\"id\":\"email_reset_1\"}", MediaType.APPLICATION_JSON));

        boolean sent = authService.requestPasswordReset("creator@example.com", "http://localhost:5173");
        assertTrue(sent);
        resendServer.verify();
        assertTrue(bodyRef.get().contains("http://localhost:5173/reset-password?token="));

        AuthActionToken storedToken = savedResetToken.get();
        assertNotNull(storedToken);
        when(tokenRepository.findByTokenHashAndTokenType(storedToken.getTokenHash(), AuthActionTokenType.PASSWORD_RESET))
                .thenReturn(Optional.of(storedToken));
        when(tokenRepository.markAsUsedIfValid(eq(storedToken.getId()), any(Instant.class))).thenReturn(1);

        // Extract raw token from email payload URL
        var matcher = java.util.regex.Pattern
                .compile("reset-password\\?token=([A-Za-z0-9_-]+)")
                .matcher(bodyRef.get());
        assertTrue(matcher.find(), "Reset token link should be present in email payload");
        String rawResetToken = matcher.group(1);

        authService.resetPassword(rawResetToken, "NewStrongPass456!");
        assertTrue(passwordEncoder.matches("NewStrongPass456!", user.getPasswordHash()));
        assertTrue(user.isEmailVerified(), "Resetting password via email link should also verify email");
        verify(tokenRepository, times(2)).invalidateActiveTokens(eq(9L), eq(AuthActionTokenType.PASSWORD_RESET), any());
    }

    @Test
    void shouldMarkUnverifiedUserDisabledInUserDetailsService() {
        User unverified = User.builder()
                .email("unverified@example.com")
                .passwordHash("hash")
                .emailVerified(false)
                .build();
        User verified = User.builder()
                .email("verified@example.com")
                .passwordHash("hash")
                .emailVerified(true)
                .build();

        when(userRepository.findByEmail("unverified@example.com")).thenReturn(Optional.of(unverified));
        when(userRepository.findByEmail("verified@example.com")).thenReturn(Optional.of(verified));

        CustomUserDetailsService detailsService = new CustomUserDetailsService(userRepository, true);
        UserDetails unverifiedDetails = detailsService.loadUserByUsername(" Unverified@Example.com ");
        UserDetails verifiedDetails = detailsService.loadUserByUsername("verified@example.com");

        assertFalse(unverifiedDetails.isEnabled());
        assertTrue(verifiedDetails.isEnabled());
    }
}
