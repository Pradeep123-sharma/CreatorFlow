package com.autodm.service;

import com.autodm.entity.InstagramAccount;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InstagramAccountService {

    private final InstagramAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final EncryptionService encryptionService;
    private final InstagramOAuthService oauthService;
    private final AutomationRuleCache ruleCache;

    @Transactional
    public void saveAccount(
            String email,
            String igUserId,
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
        account.setUsername(username);

        account.setEncryptedAccessToken(
                encryptionService.encrypt(accessToken));

        account.setTokenExpiresAt(expiresAt);

        accountRepository.save(account);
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
        accounts.forEach(account -> ruleCache.evict(account.getId()));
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
    }


    public boolean verifyAccount(String email, String igUserId) {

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

            return false;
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

        if (matched) {
            oauthService.subscribeToCommentWebhooks(igUserId, accessToken);
        }

        return matched;
    }

}