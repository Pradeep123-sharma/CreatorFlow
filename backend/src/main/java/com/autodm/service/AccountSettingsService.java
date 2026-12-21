package com.autodm.service;

import com.autodm.dto.ActiveSessionResponse;
import com.autodm.dto.ChangeEmailRequest;
import com.autodm.dto.ChangePasswordRequest;
import com.autodm.dto.ConfirmEmailChangeRequest;
import com.autodm.dto.DeleteAccountRequest;
import com.autodm.dto.EmailMessage;
import com.autodm.dto.UpdateProfileRequest;
import com.autodm.dto.UserProfileResponse;
import com.autodm.entity.AccountDeletionStatus;
import com.autodm.entity.AuthActionToken;
import com.autodm.entity.AuthActionTokenType;
import com.autodm.entity.User;
import com.autodm.entity.UserRole;
import com.autodm.entity.UserSession;
import com.autodm.filter.SessionRevocationFilter;
import com.autodm.repository.AuthActionTokenRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSessionRepository;
import com.autodm.repository.UserSubscriptionRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
import java.util.UUID;
import java.util.concurrent.Executor;

@Slf4j
@Service
public class AccountSettingsService {

    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final int BCRYPT_MAX_BYTES = 72;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final AuthActionTokenRepository tokenRepository;
    private final UserSessionRepository sessionRepository;
    private final UserSubscriptionRepository subscriptionRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionalEmailService transactionalEmailService;
    private final EmailTemplateService emailTemplateService;
    private final InstagramAccountService instagramAccountService;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;
    private final long emailVerificationTtlMinutes;
    private Executor emailExecutor = Runnable::run;

    @Autowired
    public AccountSettingsService(
            UserRepository userRepository,
            AuthActionTokenRepository tokenRepository,
            UserSessionRepository sessionRepository,
            UserSubscriptionRepository subscriptionRepository,
            PasswordEncoder passwordEncoder,
            TransactionalEmailService transactionalEmailService,
            EmailTemplateService emailTemplateService,
            InstagramAccountService instagramAccountService,
            JdbcTemplate jdbcTemplate,
            @Value("${app.auth.email-verification-ttl-minutes:1440}") long emailVerificationTtlMinutes
    ) {
        this(
                userRepository,
                tokenRepository,
                sessionRepository,
                subscriptionRepository,
                passwordEncoder,
                transactionalEmailService,
                emailTemplateService,
                instagramAccountService,
                jdbcTemplate,
                Clock.systemUTC(),
                emailVerificationTtlMinutes
        );
    }

    AccountSettingsService(
            UserRepository userRepository,
            AuthActionTokenRepository tokenRepository,
            UserSessionRepository sessionRepository,
            UserSubscriptionRepository subscriptionRepository,
            PasswordEncoder passwordEncoder,
            TransactionalEmailService transactionalEmailService,
            EmailTemplateService emailTemplateService,
            InstagramAccountService instagramAccountService,
            JdbcTemplate jdbcTemplate,
            Clock clock,
            long emailVerificationTtlMinutes
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.sessionRepository = sessionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.passwordEncoder = passwordEncoder;
        this.transactionalEmailService = transactionalEmailService;
        this.emailTemplateService = emailTemplateService;
        this.instagramAccountService = instagramAccountService;
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
        this.emailVerificationTtlMinutes = emailVerificationTtlMinutes;
    }

    @Autowired(required = false)
    void setEmailExecutor(@Qualifier("applicationTaskExecutor") Executor executor) {
        if (executor != null) {
            this.emailExecutor = executor;
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String userEmail) {
        User user = requireActiveUser(userEmail);
        return toProfileResponse(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(String userEmail, UpdateProfileRequest request) {
        User user = requireActiveUserForUpdate(userEmail);
        String fullName = normalizeFullName(request == null ? null : request.fullName());
        user.setFullName(fullName);
        User saved = userRepository.saveAndFlush(user);
        return toProfileResponse(saved);
    }

    @Transactional
    public void requestEmailChange(String userEmail, ChangeEmailRequest request, String frontendOrigin) {
        User user = requireActiveUserForUpdate(userEmail);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Current password is incorrect.");
        }

        String normalizedNewEmail = normalizeEmail(request.newEmail());
        if (normalizedNewEmail.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid email address is required.");
        }
        if (normalizedNewEmail.equals(user.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New email must be different from your current email.");
        }
        Optional<User> existing = userRepository.findByEmail(normalizedNewEmail);
        if (existing.isPresent() && !existing.get().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That email address is already in use.");
        }

        Instant now = clock.instant();
        user.setPendingEmail(normalizedNewEmail);
        userRepository.saveAndFlush(user);

        tokenRepository.invalidateActiveTokens(user.getId(), AuthActionTokenType.EMAIL_CHANGE, now);
        String rawToken = createToken(user, AuthActionTokenType.EMAIL_CHANGE, Duration.ofMinutes(emailVerificationTtlMinutes), now);

        dispatchEmail(emailTemplateService.renderEmailChangeVerification(
                normalizedNewEmail,
                rawToken,
                emailVerificationTtlMinutes,
                frontendOrigin
        ));
    }

    @Transactional
    public String confirmEmailChange(String rawToken) {
        String tokenValue = rawToken == null ? "" : rawToken.strip();
        if (tokenValue.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email change verification link is invalid or has expired.");
        }

        String tokenHash = sha256Hex(tokenValue);
        AuthActionToken token = tokenRepository
                .findByTokenHashAndTokenType(tokenHash, AuthActionTokenType.EMAIL_CHANGE)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Email change verification link is invalid or has expired."
                ));

        Instant now = clock.instant();
        if (tokenRepository.markAsUsedIfValid(token.getId(), now) == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email change verification link is invalid or has expired.");
        }

        User user = userRepository.findByIdForUpdate(token.getUser().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Account no longer exists."));
        if (user.isDeleted() || user.isSuspended()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is not active.");
        }

        String newEmail = normalizeEmail(user.getPendingEmail());
        if (newEmail.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No pending email change was found for this account.");
        }
        Optional<User> conflict = userRepository.findByEmail(newEmail);
        if (conflict.isPresent() && !conflict.get().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That email address is already in use.");
        }

        String oldEmail = user.getEmail();
        user.setEmail(newEmail);
        user.setPendingEmail(null);
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(now);
        user.revokeSessions();
        userRepository.saveAndFlush(user);

        tokenRepository.invalidateActiveTokens(user.getId(), AuthActionTokenType.EMAIL_CHANGE, now);
        sessionRepository.revokeAllForUser(user.getId(), now);
        runAfterCommit(() -> deleteSpringSessionsForPrincipal(oldEmail));

        dispatchEmail(emailTemplateService.renderEmailChangedNotice(oldEmail, newEmail));
        return newEmail;
    }

    @Transactional
    public void changePassword(String userEmail, ChangePasswordRequest request, HttpServletRequest httpRequest) {
        User user = requireActiveUserForUpdate(userEmail);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Current password is incorrect.");
        }
        String newPassword = request.newPassword();
        if (newPassword == null || newPassword.length() < 8
                || newPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be between 8 and 72 bytes.");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New password must be different from your current password.");
        }

        Instant now = clock.instant();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.revokeSessions();
        userRepository.saveAndFlush(user);
        sessionRepository.revokeAllForUser(user.getId(), now);

        String emailForCleanup = user.getEmail();
        runAfterCommit(() -> {
            invalidateCurrentHttpSession(httpRequest);
            deleteSpringSessionsForPrincipal(emailForCleanup);
        });
        dispatchEmail(emailTemplateService.renderPasswordChangedNotice(user.getEmail()));
    }

    @Transactional(readOnly = true)
    public List<ActiveSessionResponse> listActiveSessions(String userEmail, HttpServletRequest httpRequest) {
        User user = requireActiveUser(userEmail);
        String currentHash = resolveSessionHash(httpRequest);
        List<UserSession> sessions = sessionRepository
                .findAllByUser_IdAndRevokedAtIsNullAndSessionVersionOrderByLastActiveAtDesc(
                        user.getId(),
                        user.getSessionVersion()
                );

        return sessions.stream()
                .map(session -> new ActiveSessionResponse(
                        session.getId(),
                        currentHash != null && currentHash.equals(session.getSessionIdHash()),
                        summarizeUserAgent(session.getUserAgent()),
                        maskIp(session.getIpAddress()),
                        session.getCreatedAt(),
                        session.getLastActiveAt()
                ))
                .toList();
    }

    @Transactional
    public void revokeSession(String userEmail, Long sessionId, HttpServletRequest httpRequest) {
        User user = requireActiveUser(userEmail);
        String currentHash = resolveSessionHash(httpRequest);
        UserSession target = sessionRepository.findById(sessionId)
                .filter(s -> s.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found."));

        Instant now = clock.instant();
        sessionRepository.revokeByIdAndUserId(target.getId(), user.getId(), now);
        if (currentHash != null && currentHash.equals(target.getSessionIdHash())) {
            invalidateCurrentHttpSession(httpRequest);
        }
    }

    @Transactional
    public void logoutAllDevices(String userEmail, HttpServletRequest httpRequest) {
        User user = requireActiveUserForUpdate(userEmail);
        Instant now = clock.instant();
        user.revokeSessions();
        userRepository.saveAndFlush(user);
        sessionRepository.revokeAllForUser(user.getId(), now);

        String emailForCleanup = user.getEmail();
        runAfterCommit(() -> {
            invalidateCurrentHttpSession(httpRequest);
            deleteSpringSessionsForPrincipal(emailForCleanup);
        });
    }

    @Transactional
    public void deleteAccount(String userEmail, DeleteAccountRequest request, HttpServletRequest httpRequest) {
        if (request == null || !"DELETE".equals(request.confirmation() == null ? "" : request.confirmation().strip())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type DELETE to confirm permanent account deletion.");
        }

        String normalizedEmail = normalizeEmail(userEmail);
        User user = userRepository.findByEmailForUpdate(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found."));

        if (user.isDeleted() || user.getDeletionStatus() == AccountDeletionStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account deletion is already completed.");
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Current password is incorrect.");
        }

        Instant now = clock.instant();
        String originalEmail = user.getEmail();

        user.setDeletionStatus(AccountDeletionStatus.PROCESSING);
        user.setSuspended(true);
        user.setSuspendedAt(now);
        user.setSuspendedReason("Self-service account deletion");
        user.revokeSessions();
        userRepository.saveAndFlush(user);

        // Disconnect Instagram accounts, revoke provider tokens where supported, stop pending jobs, and clear caches.
        instagramAccountService.disconnect(originalEmail);

        // Terminate subscription access while retaining subscription/payment history for billing compliance.
        subscriptionRepository.cancelActiveSubscriptionsForUser(user.getId());
        jdbcTemplate.update(
                """
                UPDATE user_subscriptions
                SET status = 'CANCELED'
                WHERE user_id = ?
                  AND status IN ('INCOMPLETE', 'TRIALING', 'ACTIVE', 'PAST_DUE')
                """,
                user.getId()
        );

        // Purge personal and operational records while preserving payment_transactions, snapshots, and audit logs.
        jdbcTemplate.update("DELETE FROM auth_action_tokens WHERE user_id = ?", user.getId());
        sessionRepository.deleteAllByUserId(user.getId());
        jdbcTemplate.update("DELETE FROM follow_gate_sessions WHERE user_id = ?", user.getId());
        jdbcTemplate.update("DELETE FROM activity_logs WHERE user_id = ?", user.getId());
        jdbcTemplate.update("DELETE FROM monthly_dm_usage_alerts WHERE user_id = ?", user.getId());
        jdbcTemplate.update("DELETE FROM delivery_quota_reservations WHERE user_id = ?", user.getId());
        jdbcTemplate.update("DELETE FROM monthly_user_dm_usage WHERE user_id = ?", user.getId());
        jdbcTemplate.update("DELETE FROM monthly_dm_usage WHERE user_id = ?", user.getId());
        jdbcTemplate.update(
                """
                UPDATE message_deliveries
                SET meta_recipient_id = 'REDACTED',
                    comment_id = CONCAT('REDACTED-', id),
                    meta_message_id = NULL
                WHERE user_id = ?
                """,
                user.getId()
        );

        // Permanently anonymize user PII while keeping the row so RESTRICT payment FKs remain intact.
        String anonymizedEmail = "deleted-" + user.getId() + "-" + UUID.randomUUID() + "@deleted.influexa.local";
        user.setEmail(anonymizedEmail);
        user.setFullName(null);
        user.setPendingEmail(null);
        user.setEmailVerified(false);
        user.setEmailVerifiedAt(null);
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setDeleted(true);
        user.setDeletedAt(now);
        user.setDeletionStatus(AccountDeletionStatus.COMPLETED);
        user.revokeSessions();
        userRepository.saveAndFlush(user);

        runAfterCommit(() -> {
            invalidateCurrentHttpSession(httpRequest);
            deleteSpringSessionsForPrincipal(originalEmail);
        });
        dispatchEmail(emailTemplateService.renderAccountDeletedNotice(originalEmail));
        log.info("Completed permanent self-service account deletion for userId={}", user.getId());
    }

    private User requireActiveUser(String email) {
        String normalized = normalizeEmail(email);
        return userRepository.findByEmail(normalized)
                .filter(user -> !user.isDeleted() && !user.isSuspended())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found."));
    }

    private User requireActiveUserForUpdate(String email) {
        String normalized = normalizeEmail(email);
        return userRepository.findByEmailForUpdate(normalized)
                .filter(user -> !user.isDeleted() && !user.isSuspended())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found."));
    }

    private UserProfileResponse toProfileResponse(User user) {
        String role = user.getRole() != null ? user.getRole().name() : UserRole.USER.name();
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.isEmailVerified(),
                user.getPendingEmail(),
                role,
                user.getCreatedAt()
        );
    }

    private String createToken(User user, AuthActionTokenType type, Duration ttl, Instant now) {
        byte[] randomBytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        AuthActionToken token = AuthActionToken.builder()
                .user(user)
                .tokenType(type)
                .tokenHash(sha256Hex(rawToken))
                .expiresAt(now.plus(ttl))
                .createdAt(now)
                .build();
        tokenRepository.save(token);
        return rawToken;
    }

    private void dispatchEmail(EmailMessage message) {
        try {
            emailExecutor.execute(() -> {
                if (!transactionalEmailService.send(message)) {
                    log.warn("Account settings email delivery failed for template {}", message.templateName());
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Account settings email queue unavailable for template {}", message.templateName());
        }
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private void deleteSpringSessionsForPrincipal(String principalEmail) {
        if (jdbcTemplate == null || principalEmail == null || principalEmail.isBlank()) {
            return;
        }
        try {
            jdbcTemplate.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", principalEmail);
        } catch (RuntimeException ex) {
            log.debug("Spring session cleanup skipped for principal={}: {}", principalEmail, ex.getMessage());
        }
    }

    private static void invalidateCurrentHttpSession(HttpServletRequest request) {
        if (request != null) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                try {
                    session.invalidate();
                } catch (IllegalStateException ignored) {
                    // Already invalidated
                }
            }
        }
        SecurityContextHolder.clearContext();
    }

    private static String resolveSessionHash(HttpServletRequest request) {
        if (request == null) return null;
        HttpSession session = request.getSession(false);
        return session != null ? SessionRevocationFilter.sha256Hex(session.getId()) : null;
    }

    private static String normalizeEmail(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeFullName(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().replaceAll("\\s+", " ");
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String summarizeUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "Web browser";
        }
        String ua = userAgent;
        if (ua.contains("Edg/")) return "Microsoft Edge";
        if (ua.contains("Chrome/") && !ua.contains("Edg/")) return "Google Chrome";
        if (ua.contains("Firefox/")) return "Mozilla Firefox";
        if (ua.contains("Safari/") && !ua.contains("Chrome/")) return "Safari";
        return ua.length() > 60 ? ua.substring(0, 60) + "…" : ua;
    }

    private static String maskIp(String ip) {
        if (ip == null || ip.isBlank()) return "Unknown IP";
        return ip.strip();
    }

    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
