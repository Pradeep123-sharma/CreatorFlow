package com.autodm.service;

import com.autodm.config.AdminBootstrapRunner;
import com.autodm.dto.EmailMessage;
import com.autodm.dto.RegisterRequest;
import com.autodm.entity.AuthActionToken;
import com.autodm.entity.AuthActionTokenType;
import com.autodm.entity.User;
import com.autodm.entity.UserRole;
import com.autodm.repository.AuthActionTokenRepository;
import com.autodm.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

@Slf4j
@Service
public class AuthService {

    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final AuthActionTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionalEmailService transactionalEmailService;
    private final EmailTemplateService emailTemplateService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final boolean requireEmailVerification;
    private final long emailVerificationTtlMinutes;
    private final long passwordResetTtlMinutes;
    private final long resendCooldownSeconds;
    private final List<String> bootstrapAdminEmails;
    private final SubscriptionService subscriptionService;

    @Autowired
    public AuthService(
            UserRepository userRepository,
            AuthActionTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            TransactionalEmailService transactionalEmailService,
            EmailTemplateService emailTemplateService,
            TransactionTemplate transactionTemplate,
            @Value("${app.auth.require-email-verification:true}") boolean requireEmailVerification,
            @Value("${app.auth.email-verification-ttl-minutes:1440}") long emailVerificationTtlMinutes,
            @Value("${app.auth.password-reset-ttl-minutes:30}") long passwordResetTtlMinutes,
            @Value("${app.auth.resend-cooldown-seconds:60}") long resendCooldownSeconds,
            @Value("${app.admin.bootstrap-emails:}") String bootstrapAdminEmailsCsv,
            SubscriptionService subscriptionService
    ) {
        this(
                userRepository,
                tokenRepository,
                passwordEncoder,
                transactionalEmailService,
                emailTemplateService,
                transactionTemplate,
                Clock.systemUTC(),
                requireEmailVerification,
                emailVerificationTtlMinutes,
                passwordResetTtlMinutes,
                resendCooldownSeconds,
                AdminBootstrapRunner.parseEmails(bootstrapAdminEmailsCsv),
                subscriptionService
        );
    }

    AuthService(
            UserRepository userRepository,
            AuthActionTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            TransactionalEmailService transactionalEmailService,
            EmailTemplateService emailTemplateService,
            TransactionTemplate transactionTemplate,
            Clock clock,
            boolean requireEmailVerification,
            long emailVerificationTtlMinutes,
            long passwordResetTtlMinutes,
            long resendCooldownSeconds
    ) {
        this(
                userRepository,
                tokenRepository,
                passwordEncoder,
                transactionalEmailService,
                emailTemplateService,
                transactionTemplate,
                clock,
                requireEmailVerification,
                emailVerificationTtlMinutes,
                passwordResetTtlMinutes,
                resendCooldownSeconds,
                List.of()
        );
    }

    AuthService(
            UserRepository userRepository,
            AuthActionTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            TransactionalEmailService transactionalEmailService,
            EmailTemplateService emailTemplateService,
            TransactionTemplate transactionTemplate,
            Clock clock,
            boolean requireEmailVerification,
            long emailVerificationTtlMinutes,
            long passwordResetTtlMinutes,
            long resendCooldownSeconds,
            List<String> bootstrapAdminEmails
    ) {
        this(
                userRepository,
                tokenRepository,
                passwordEncoder,
                transactionalEmailService,
                emailTemplateService,
                transactionTemplate,
                clock,
                requireEmailVerification,
                emailVerificationTtlMinutes,
                passwordResetTtlMinutes,
                resendCooldownSeconds,
                bootstrapAdminEmails,
                null
        );
    }

    AuthService(
            UserRepository userRepository,
            AuthActionTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            TransactionalEmailService transactionalEmailService,
            EmailTemplateService emailTemplateService,
            TransactionTemplate transactionTemplate,
            Clock clock,
            boolean requireEmailVerification,
            long emailVerificationTtlMinutes,
            long passwordResetTtlMinutes,
            long resendCooldownSeconds,
            List<String> bootstrapAdminEmails,
            SubscriptionService subscriptionService
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.transactionalEmailService = transactionalEmailService;
        this.emailTemplateService = emailTemplateService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.requireEmailVerification = requireEmailVerification;
        this.emailVerificationTtlMinutes = Math.max(1L, emailVerificationTtlMinutes);
        this.passwordResetTtlMinutes = Math.max(1L, passwordResetTtlMinutes);
        this.resendCooldownSeconds = Math.max(0L, resendCooldownSeconds);
        this.bootstrapAdminEmails = bootstrapAdminEmails == null ? List.of() : bootstrapAdminEmails;
        this.subscriptionService = subscriptionService;
    }

    public record RegisterResult(boolean verificationRequired, boolean emailSent) {}

    public record VerifyEmailResult(boolean verified, String message) {}

    public void register(RegisterRequest request) {
        register(request, null);
    }

    public RegisterResult register(RegisterRequest request, String frontendOrigin) {
        String email = normalizeEmail(request.email());
        validatePasswordByteLength(request.password());

        String passwordHash = passwordEncoder.encode(request.password());

        IssuedToken issued;
        try {
            issued = inTransaction(() -> registerIfNew(email, passwordHash));
        } catch (DataIntegrityViolationException ex) {
            // A concurrent registration may have won the unique email constraint.
            if (!userRepository.existsByEmail(email)) {
                throw ex;
            }
            issued = null;
        }
        if (issued != null) {
            EmailMessage message = emailTemplateService.renderEmailVerification(
                    issued.email(), issued.rawToken(), emailVerificationTtlMinutes, frontendOrigin);
            dispatchAuthEmail(message);
        }
        return new RegisterResult(requireEmailVerification, issued != null);
    }

    private IssuedToken registerIfNew(String email, String passwordHash) {
        if (userRepository.existsByEmail(email)) {
            return null;
        }
        Instant now = clock.instant();
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordHash);
        user.setEmailVerified(!requireEmailVerification);
        user.setEmailVerifiedAt(requireEmailVerification ? null : now);

        user = userRepository.saveAndFlush(user);

        if (!requireEmailVerification) {
            if (subscriptionService != null) {
                subscriptionService.ensureDefaultFreeSubscriptionIfEligible(user.getId());
            }
            return null;
        }

        String rawToken = createAndStoreToken(
                user,
                AuthActionTokenType.EMAIL_VERIFICATION,
                Duration.ofMinutes(emailVerificationTtlMinutes),
                now
        );
        return new IssuedToken(user.getEmail(), rawToken);
    }

    // Keep provider latency out of public auth responses. Direct callers can use synchronous delivery.
    private java.util.concurrent.Executor emailExecutor = Runnable::run;

    @Autowired
    void setEmailExecutor(@org.springframework.beans.factory.annotation.Qualifier("applicationTaskExecutor")
                          java.util.concurrent.Executor executor) {
        this.emailExecutor = executor;
    }

    private boolean dispatchAuthEmail(EmailMessage message) {
        try {
            emailExecutor.execute(() -> {
                if (!transactionalEmailService.send(message)) {
                    log.warn("Auth email delivery failed for template {}", message.templateName());
                }
            });
            return true;
        } catch (java.util.concurrent.RejectedExecutionException ex) {
            log.warn("Auth email queue unavailable");
            return false;
        }
    }

    @Transactional
    public VerifyEmailResult verifyEmail(String rawToken) {
        String tokenValue = rawToken == null ? "" : rawToken.strip();
        if (tokenValue.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Verification link is invalid or has expired."
            );
        }

        String tokenHash = sha256Hex(tokenValue);
        AuthActionToken token = tokenRepository
                .findByTokenHashAndTokenType(tokenHash, AuthActionTokenType.EMAIL_VERIFICATION)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Verification link is invalid or has expired."
                ));

        User user = token.getUser();
        if (token.getUsedAt() != null && user.isEmailVerified()) {
            return new VerifyEmailResult(true, "Your email is already verified. You can log in.");
        }

        Instant now = clock.instant();
        int updated = tokenRepository.markAsUsedIfValid(token.getId(), now);
        if (updated == 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Verification link is invalid or has expired."
            );
        }

        if (!user.isEmailVerified()) {
            user.setEmailVerified(true);
            user.setEmailVerifiedAt(now);
        }
        if (bootstrapAdminEmails.contains(user.getEmail()) && user.getRole() != UserRole.ADMIN) {
            user.setRole(UserRole.ADMIN);
            log.info("Promoted bootstrap admin user {} on email verification", user.getEmail());
        }
        userRepository.save(user);
        tokenRepository.invalidateActiveTokens(user.getId(), AuthActionTokenType.EMAIL_VERIFICATION, now);
        if (subscriptionService != null) {
            subscriptionService.ensureDefaultFreeSubscriptionIfEligible(user.getId());
        }

        return new VerifyEmailResult(true, "Email verified successfully. You can now log in.");
    }

    public boolean resendVerificationEmail(String rawEmail, String frontendOrigin) {
        String email = normalizeEmail(rawEmail);
        if (email.isEmpty()) {
            return false;
        }

        IssuedToken issued = inTransaction(() -> {
            Optional<User> userOpt = userRepository.findByEmail(email);
            if (userOpt.isEmpty()) {
                return null;
            }
            User user = userOpt.get();
            if (user.isEmailVerified()) {
                return null;
            }

            Instant now = clock.instant();
            if (isWithinCooldown(user.getId(), AuthActionTokenType.EMAIL_VERIFICATION, now)) {
                return null;
            }

            tokenRepository.invalidateActiveTokens(user.getId(), AuthActionTokenType.EMAIL_VERIFICATION, now);
            String rawToken = createAndStoreToken(
                    user,
                    AuthActionTokenType.EMAIL_VERIFICATION,
                    Duration.ofMinutes(emailVerificationTtlMinutes),
                    now
            );
            return new IssuedToken(user.getEmail(), rawToken);
        });

        if (issued == null) {
            return false;
        }

        EmailMessage message = emailTemplateService.renderEmailVerification(
                issued.email(),
                issued.rawToken(),
                emailVerificationTtlMinutes,
                frontendOrigin
        );
        return dispatchAuthEmail(message);
    }

    public boolean requestPasswordReset(String rawEmail, String frontendOrigin) {
        String email = normalizeEmail(rawEmail);
        if (email.isEmpty()) {
            return false;
        }

        IssuedToken issued = inTransaction(() -> {
            Optional<User> userOpt = userRepository.findByEmail(email);
            if (userOpt.isEmpty()) {
                return null;
            }
            User user = userOpt.get();
            Instant now = clock.instant();
            if (isWithinCooldown(user.getId(), AuthActionTokenType.PASSWORD_RESET, now)) {
                return null;
            }

            tokenRepository.invalidateActiveTokens(user.getId(), AuthActionTokenType.PASSWORD_RESET, now);
            String rawToken = createAndStoreToken(
                    user,
                    AuthActionTokenType.PASSWORD_RESET,
                    Duration.ofMinutes(passwordResetTtlMinutes),
                    now
            );
            return new IssuedToken(user.getEmail(), rawToken);
        });

        if (issued == null) {
            return false;
        }

        EmailMessage message = emailTemplateService.renderPasswordReset(
                issued.email(),
                issued.rawToken(),
                passwordResetTtlMinutes,
                frontendOrigin
        );
        return dispatchAuthEmail(message);
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        String tokenValue = rawToken == null ? "" : rawToken.strip();
        if (tokenValue.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password reset link is invalid or has expired."
            );
        }

        validatePasswordByteLength(newPassword);

        String tokenHash = sha256Hex(tokenValue);
        AuthActionToken token = tokenRepository
                .findByTokenHashAndTokenType(tokenHash, AuthActionTokenType.PASSWORD_RESET)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Password reset link is invalid or has expired."
                ));

        Instant now = clock.instant();
        int updated = tokenRepository.markAsUsedIfValid(token.getId(), now);
        if (updated == 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password reset link is invalid or has expired."
            );
        }

        User user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.revokeSessions();
        if (!user.isEmailVerified()) {
            user.setEmailVerified(true);
            user.setEmailVerifiedAt(now);
            tokenRepository.invalidateActiveTokens(user.getId(), AuthActionTokenType.EMAIL_VERIFICATION, now);
        }
        userRepository.save(user);
        tokenRepository.invalidateActiveTokens(user.getId(), AuthActionTokenType.PASSWORD_RESET, now);
    }

    private boolean isWithinCooldown(Long userId, AuthActionTokenType type, Instant now) {
        if (resendCooldownSeconds <= 0) {
            return false;
        }
        return tokenRepository.findTopByUserIdAndTokenTypeOrderByIdDesc(userId, type)
                .filter(existing -> existing.getUsedAt() == null)
                .filter(existing -> existing.getCreatedAt() != null
                        && existing.getCreatedAt().isAfter(now.minusSeconds(resendCooldownSeconds)))
                .isPresent();
    }

    private String createAndStoreToken(
            User user,
            AuthActionTokenType type,
            Duration ttl,
            Instant now
    ) {
        String rawToken = generateRawToken();
        AuthActionToken entity = AuthActionToken.builder()
                .user(user)
                .tokenType(type)
                .tokenHash(sha256Hex(rawToken))
                .expiresAt(now.plus(ttl))
                .createdAt(now)
                .build();
        tokenRepository.save(entity);
        return rawToken;
    }

    private <T> T inTransaction(Supplier<T> work) {
        if (transactionTemplate == null) {
            return work.get();
        }
        return transactionTemplate.execute(status -> work.get());
    }

    private static void validatePasswordByteLength(String password) {
        if (password == null || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password exceeds BCrypt byte limit"
            );
        }
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private record IssuedToken(String email, String rawToken) {}
}
