package com.autodm.service;

import com.autodm.entity.InstagramAccount;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
public class InstagramAccountService {

    private final InstagramAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final EncryptionService encryptionService;
    private final InstagramOAuthService oauthService;
    private final AutomationRuleCache ruleCache;
    private final InstagramMediaCache mediaCache;
    private final EntitlementService entitlementService;
    private final MonthlyDmUsageService monthlyDmUsageService;
    private JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    public void setJdbcTemplate(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public InstagramAccountService(
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EncryptionService encryptionService,
            InstagramOAuthService oauthService,
            AutomationRuleCache ruleCache
    ) {
        this(accountRepository, userRepository, encryptionService, oauthService, ruleCache, new InstagramMediaCache(0), null, null);
    }

    public InstagramAccountService(
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EncryptionService encryptionService,
            InstagramOAuthService oauthService,
            AutomationRuleCache ruleCache,
            InstagramMediaCache mediaCache
    ) {
        this(accountRepository, userRepository, encryptionService, oauthService, ruleCache, mediaCache, null, null);
    }

    @Autowired
    public InstagramAccountService(
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EncryptionService encryptionService,
            InstagramOAuthService oauthService,
            AutomationRuleCache ruleCache,
            InstagramMediaCache mediaCache,
            EntitlementService entitlementService,
            MonthlyDmUsageService monthlyDmUsageService
    ) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.encryptionService = encryptionService;
        this.oauthService = oauthService;
        this.ruleCache = ruleCache;
        this.mediaCache = mediaCache;
        this.entitlementService = entitlementService;
        this.monthlyDmUsageService = monthlyDmUsageService;
    }

    @Transactional
    public void saveAccount(
            String email,
            String igUserId,
            String username,
            String accessToken,
            Instant expiresAt) {
        saveAccount(email, igUserId, null, username, accessToken, expiresAt);
    }

    @Transactional
    public void saveAccount(
            String email,
            String igUserId,
            String metaUserId,
            String username,
            String accessToken,
            Instant expiresAt) {

        var user = userRepository.findByEmailForUpdate(email)
                .orElseThrow(() ->
                        new IllegalStateException("User not found"));

        if (user.isDeleted() || user.isSuspended()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account suspended");
        }

        var account = accountRepository
                .findByIgUserId(igUserId)
                .orElseGet(InstagramAccount::new);

        if (account.getId() != null &&
                !account.getUser().getId().equals(user.getId())) {

            throw new IllegalStateException(
                    "Instagram account already connected to another user");
        }

        if (account.getId() == null && entitlementService != null) {
            EntitlementResult<Long> limitResult =
                    entitlementService.getNumericLimit(user.getId(), PlanFeatureKey.INSTAGRAM_ACCOUNTS.key());
            long limit = limitResult.status() == EntitlementResult.Status.AVAILABLE
                    ? limitResult.value().orElse(0L)
                    : 1L;
            long currentCount = accountRepository.countByUserId(user.getId());
            if (currentCount >= limit) {
                String message = limitResult.status() == EntitlementResult.Status.AVAILABLE
                        ? "Instagram account limit reached (" + currentCount + "/" + limit + ") for your current plan"
                        : "You can connect up to 1 Instagram account without a plan. Upgrade your plan to connect more.";
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
            }
        }

        account.setUser(user);
        account.setIgUserId(igUserId);
        if (metaUserId != null && !metaUserId.isBlank()) {
            account.setMetaUserId(metaUserId.strip());
        }
        account.setUsername(username);

        account.setEncryptedAccessToken(
                encryptionService.encrypt(accessToken));

        account.setTokenExpiresAt(expiresAt);
        account.setTokenRefreshError(null);
        account.setExpiryAlertSentForExpiry(null);

        InstagramAccount saved = accountRepository.save(account);
        if (saved.getId() != null) {
            mediaCache.evictAccount(saved.getId());
            if (monthlyDmUsageService != null) {
                monthlyDmUsageService.relinkAccountUsage(user.getId(), igUserId, saved.getId());
            }
        }
    }

    @Transactional(readOnly = true)
    public List<InstagramAccount> getAccounts(String email) {

        var user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalStateException("User not found"));

        return accountRepository.findAllByUserId(user.getId());
    }

    @Transactional
    public void disconnect(String email) {

        var user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalStateException("User not found"));

        var accounts = accountRepository
                .findAllByUserId(user.getId());

        accounts.forEach(account -> prepareAccountForDisconnect(account, true));
        accountRepository.deleteAll(accounts);
        accounts.forEach(account -> {
            ruleCache.evict(account.getId());
            mediaCache.evictAccount(account.getId());
        });
    }

    @Transactional
    public void disconnect(String email, Long accountId) {
        if (accountId == null) {
            disconnect(email);
            return;
        }

        var user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalStateException("User not found"));

        var account = accountRepository.findById(accountId)
                .filter(existing -> existing.getUser().getId().equals(user.getId()))
                .orElseThrow(() ->
                        new IllegalArgumentException("Instagram account not found"));

        boolean isLastAccount = accountRepository.countByUserId(user.getId()) <= 1;
        prepareAccountForDisconnect(account, isLastAccount);
        accountRepository.delete(account);
        ruleCache.evict(account.getId());
        mediaCache.evictAccount(account.getId());
    }

    private void prepareAccountForDisconnect(InstagramAccount account, boolean revokeProviderPermissions) {
        if (account == null) {
            return;
        }
        String accessToken = null;
        if (account.getEncryptedAccessToken() != null && !account.getEncryptedAccessToken().isBlank()) {
            try {
                accessToken = encryptionService.decrypt(account.getEncryptedAccessToken());
            } catch (RuntimeException ignored) {
                // Ignore decryption issues during cleanup so disconnect cannot be blocked.
            }
        }
        if (oauthService != null && accessToken != null) {
            try {
                oauthService.unsubscribeWebhooks(account.getIgUserId(), accessToken);
                if (revokeProviderPermissions) {
                    oauthService.revokePermissions(accessToken);
                }
            } catch (RuntimeException ignored) {
                // Best-effort remote revocation; local disconnect must always succeed.
            }
        }
        account.setEncryptedAccessToken("");
        account.setTokenRefreshError(null);
        account.setTokenExpiresAt(null);
        if (jdbcTemplate != null && account.getId() != null) {
            jdbcTemplate.update(
                    """
                    UPDATE message_deliveries
                    SET status = 'FAILED',
                        error_code = 'INSTAGRAM_ACCOUNT_DISCONNECTED'
                    WHERE instagram_account_id = ?
                      AND status IN ('PENDING', 'RETRY', 'PROCESSING')
                    """,
                    account.getId()
            );
            jdbcTemplate.update(
                    "DELETE FROM follow_gate_sessions WHERE instagram_account_id = ?",
                    account.getId()
            );
        }
    }


    public boolean verifyAccount(String email, String igUserId) {
        return verifyAccountDetailed(email, igUserId).verified();
    }

    public AccountVerificationResult verifyAccountDetailed(String email, String igUserId) {

        var accounts = getAccounts(email);

        var account = accounts.stream()
                .filter(a -> igUserId.equals(a.getIgUserId()))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Instagram account not found"
                        ));

        if (account.getTokenExpiresAt() != null
                && !account.getTokenExpiresAt()
                .isAfter(Instant.now())) {

            return new AccountVerificationResult(false, false, "Access token expired");
        }

        String accessToken = encryptionService.decrypt(
                account.getEncryptedAccessToken()
        );

        var profiles = oauthService.fetchInstagramAccounts(
                accessToken
        );

        boolean matched = profiles.stream()
                .anyMatch(profile ->
                        igUserId.equals(profile.userId()));

        if (!matched) {
            return new AccountVerificationResult(false, false, "Account not returned by Meta");
        }

        InstagramOAuthService.WebhookSubscriptionResult subscription =
                oauthService.subscribeToCommentWebhooksDetailed(igUserId, accessToken);
        boolean subscribed = subscription != null && subscription.subscribed();
        String webhookError = subscription != null ? subscription.errorMessage() : null;

        return new AccountVerificationResult(true, subscribed, webhookError);
    }

    public record AccountVerificationResult(
            boolean verified,
            boolean webhookSubscribed,
            String webhookError
    ) {
    }

}