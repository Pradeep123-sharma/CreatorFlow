package com.autodm.service;

import com.autodm.dto.EmailMessage;
import com.autodm.dto.ShortLivedTokenResponse;
import com.autodm.entity.InstagramAccount;
import com.autodm.repository.InstagramAccountRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Service
public class InstagramTokenRefreshService {

    private static final long DEFAULT_LONG_LIVED_DAYS = 60L;

    private final InstagramAccountRepository accountRepository;
    private final InstagramOAuthService oauthService;
    private final EncryptionService encryptionService;
    private final InstagramMediaCache mediaCache;
    private final EmailTemplateService emailTemplateService;
    private final TransactionalEmailService emailService;
    private final boolean enabled;
    private final int refreshBeforeDays;
    private final int alertThresholdDays;
    private final String appRole;
    private final Clock clock;

    @Autowired
    public InstagramTokenRefreshService(
            InstagramAccountRepository accountRepository,
            InstagramOAuthService oauthService,
            EncryptionService encryptionService,
            InstagramMediaCache mediaCache,
            EmailTemplateService emailTemplateService,
            TransactionalEmailService emailService,
            @Value("${app.token-refresh.enabled:true}") boolean enabled,
            @Value("${app.token-refresh.refresh-before-days:10}") int refreshBeforeDays,
            @Value("${app.token-refresh.alert-threshold-days:5}") int alertThresholdDays,
            @Value("${app.role:all}") String appRole
    ) {
        this(
                accountRepository,
                oauthService,
                encryptionService,
                mediaCache,
                emailTemplateService,
                emailService,
                enabled,
                refreshBeforeDays,
                alertThresholdDays,
                appRole,
                Clock.system(ZoneId.of("Asia/Kolkata"))
        );
    }

    InstagramTokenRefreshService(
            InstagramAccountRepository accountRepository,
            InstagramOAuthService oauthService,
            EncryptionService encryptionService,
            InstagramMediaCache mediaCache,
            EmailTemplateService emailTemplateService,
            TransactionalEmailService emailService,
            boolean enabled,
            int refreshBeforeDays,
            int alertThresholdDays,
            String appRole,
            Clock clock
    ) {
        this.accountRepository = accountRepository;
        this.oauthService = oauthService;
        this.encryptionService = encryptionService;
        this.mediaCache = mediaCache;
        this.emailTemplateService = emailTemplateService;
        this.emailService = emailService;
        this.enabled = enabled;
        this.refreshBeforeDays = Math.max(1, refreshBeforeDays);
        this.alertThresholdDays = Math.max(1, alertThresholdDays);
        this.appRole = appRole;
        this.clock = clock;
    }

    @Scheduled(
            cron = "${app.token-refresh.cron:0 0 3 * * *}",
            zone = "${app.timezone:Asia/Kolkata}"
    )
    public void refreshExpiringTokens() {
        if (!enabled || "web".equalsIgnoreCase(appRole != null ? appRole.strip() : "")) {
            return;
        }

        Instant now = Instant.now(clock);
        Instant refreshCutoff = now.plus(refreshBeforeDays, ChronoUnit.DAYS);
        List<InstagramAccount> candidates = accountRepository.findAccountsNeedingTokenRefresh(now, refreshCutoff);

        if (candidates.isEmpty()) {
            return;
        }

        int refreshedCount = 0;
        int failedCount = 0;
        int alertedCount = 0;

        for (InstagramAccount account : candidates) {
            try {
                String currentToken = encryptionService.decrypt(account.getEncryptedAccessToken());
                if (currentToken == null || currentToken.isBlank()) {
                    throw new IllegalStateException("ACCESS_TOKEN_NOT_AVAILABLE");
                }

                ShortLivedTokenResponse refreshed = oauthService.refreshLongLivedToken(currentToken);
                long expiresInSeconds = (refreshed.expiresIn() != null && refreshed.expiresIn() > 0)
                        ? refreshed.expiresIn()
                        : Duration.ofDays(DEFAULT_LONG_LIVED_DAYS).toSeconds();

                account.setEncryptedAccessToken(encryptionService.encrypt(refreshed.accessToken()));
                account.setTokenExpiresAt(now.plusSeconds(expiresInSeconds));
                account.setTokenRefreshAttemptedAt(now);
                account.setTokenRefreshError(null);
                account.setExpiryAlertSentForExpiry(null);
                accountRepository.save(account);

                if (mediaCache != null && account.getId() != null) {
                    mediaCache.evictAccount(account.getId());
                }
                refreshedCount++;
            } catch (RuntimeException ex) {
                failedCount++;
                String errorSummary = truncateError(ex.getMessage());
                account.setTokenRefreshAttemptedAt(now);
                account.setTokenRefreshError(errorSummary);

                if (maybeSendExpiryWarningEmail(account, now, errorSummary)) {
                    alertedCount++;
                }

                accountRepository.save(account);
                log.warn("Token refresh failed for igUserId={} username={}: {}",
                        account.getIgUserId(), account.getUsername(), errorSummary);
            }
        }

        log.info("Daily Instagram token refresh finished: checked={}, refreshed={}, failed={}, alertsSent={}",
                candidates.size(), refreshedCount, failedCount, alertedCount);
    }

    private boolean maybeSendExpiryWarningEmail(InstagramAccount account, Instant now, String errorSummary) {
        Instant expiresAt = account.getTokenExpiresAt();
        if (expiresAt == null || !expiresAt.isAfter(now)) {
            return false;
        }

        Instant alertCutoff = now.plus(alertThresholdDays, ChronoUnit.DAYS);
        if (expiresAt.isAfter(alertCutoff)) {
            return false;
        }

        if (expiresAt.equals(account.getExpiryAlertSentForExpiry())) {
            return false;
        }

        String recipientEmail = account.getUser() != null ? account.getUser().getEmail() : null;
        if (recipientEmail == null || recipientEmail.isBlank()) {
            return false;
        }

        long remainingSeconds = Duration.between(now, expiresAt).toSeconds();
        long daysLeft = Math.max(1L, (remainingSeconds + 86399L) / 86400L);

        EmailMessage email = emailTemplateService.renderTokenExpiryWarning(
                recipientEmail,
                account.getUsername(),
                daysLeft,
                expiresAt,
                errorSummary
        );
        boolean sent = emailService.send(email);
        if (sent) {
            account.setExpiryAlertSentForExpiry(expiresAt);
        }
        return sent;
    }

    private static String truncateError(String message) {
        if (message == null || message.isBlank()) {
            return "Token refresh failed";
        }
        String trimmed = message.strip();
        return trimmed.length() <= 255 ? trimmed : trimmed.substring(0, 255);
    }
}
