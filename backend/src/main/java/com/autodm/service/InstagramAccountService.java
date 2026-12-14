package com.autodm.service;

import com.autodm.entity.InstagramAccount;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public InstagramAccountService(
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EncryptionService encryptionService,
            InstagramOAuthService oauthService,
            AutomationRuleCache ruleCache
    ) {
        this(accountRepository, userRepository, encryptionService, oauthService, ruleCache, new InstagramMediaCache(0));
    }

    @Autowired
    public InstagramAccountService(
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EncryptionService encryptionService,
            InstagramOAuthService oauthService,
            AutomationRuleCache ruleCache,
            InstagramMediaCache mediaCache
    ) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.encryptionService = encryptionService;
        this.oauthService = oauthService;
        this.ruleCache = ruleCache;
        this.mediaCache = mediaCache;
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

        var user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalStateException("User not found"));

        var account = accountRepository
                .findByIgUserId(igUserId)
                .orElseGet(InstagramAccount::new);

        if (account.getId() != null &&
                !account.getUser().getId().equals(user.getId())) {

            throw new IllegalStateException(
                    "Instagram account already connected to another user");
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

        accountRepository.save(account);
        if (account.getId() != null) {
            mediaCache.evictAccount(account.getId());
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

        accountRepository.delete(account);
        ruleCache.evict(account.getId());
        mediaCache.evictAccount(account.getId());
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