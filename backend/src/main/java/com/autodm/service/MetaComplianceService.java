package com.autodm.service;

import com.autodm.entity.InstagramAccount;
import com.autodm.entity.MetaComplianceRequest;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.MetaComplianceRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MetaComplianceService {

    public static final String TYPE_DEAUTHORIZE = "DEAUTHORIZE";
    public static final String TYPE_DATA_DELETION = "DATA_DELETION";
    public static final String STATUS_COMPLETED = "COMPLETED";

    public record ComplianceActionResult(
            String confirmationCode,
            int accountsAffected,
            String status
    ) {
    }

    public record DataDeletionStatus(
            String confirmationCode,
            String status,
            int accountsAffected,
            Instant requestedAt,
            Instant completedAt
    ) {
    }

    private final MetaSignedRequestService signedRequestService;
    private final InstagramAccountRepository accountRepository;
    private final MetaComplianceRequestRepository complianceRequestRepository;
    private final AutomationRuleCache ruleCache;
    private final InstagramMediaCache mediaCache;
    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public ComplianceActionResult handleDeauthorize(String signedRequest) {
        var parsed = signedRequestService.parseAndVerify(signedRequest);
        String metaUserId = parsed.userId();
        Instant now = Instant.now();

        List<InstagramAccount> accounts = accountRepository.findAllByMetaUserIdOrIgUserId(metaUserId, metaUserId);
        int affected = accounts.size();

        if (!accounts.isEmpty()) {
            accountRepository.deleteAll(accounts);
            evictCaches(accounts);
        }

        String confirmationCode = "deauth_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        complianceRequestRepository.save(MetaComplianceRequest.builder()
                .requestType(TYPE_DEAUTHORIZE)
                .metaUserId(metaUserId)
                .confirmationCode(confirmationCode)
                .status(STATUS_COMPLETED)
                .accountsAffected(affected)
                .details(affected > 0
                        ? "Disconnected " + affected + " Instagram account(s) on Meta deauthorize callback"
                        : "No matching connected Instagram accounts found")
                .requestedAt(now)
                .completedAt(now)
                .build());

        log.info("Processed Meta deauthorize callback metaUserId={} accountsAffected={}", metaUserId, affected);
        return new ComplianceActionResult(confirmationCode, affected, STATUS_COMPLETED);
    }

    @Transactional
    public ComplianceActionResult handleDataDeletion(String signedRequest) {
        var parsed = signedRequestService.parseAndVerify(signedRequest);
        String metaUserId = parsed.userId();
        Instant now = Instant.now();

        List<InstagramAccount> accounts = accountRepository.findAllByMetaUserIdOrIgUserId(metaUserId, metaUserId);
        int affected = accounts.size();

        if (!accounts.isEmpty()) {
            purgeAssociatedRecords(accounts);
            accountRepository.deleteAll(accounts);
            evictCaches(accounts);
        }

        String confirmationCode = "del_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        complianceRequestRepository.save(MetaComplianceRequest.builder()
                .requestType(TYPE_DATA_DELETION)
                .metaUserId(metaUserId)
                .confirmationCode(confirmationCode)
                .status(STATUS_COMPLETED)
                .accountsAffected(affected)
                .details(affected > 0
                        ? "Deleted data for " + affected + " Instagram account(s)"
                        : "No matching Instagram account data stored")
                .requestedAt(now)
                .completedAt(now)
                .build());

        log.info("Processed Meta data deletion callback metaUserId={} confirmationCode={} accountsAffected={}",
                metaUserId, confirmationCode, affected);
        return new ComplianceActionResult(confirmationCode, affected, STATUS_COMPLETED);
    }

    @Transactional(readOnly = true)
    public Optional<DataDeletionStatus> getDataDeletionStatus(String confirmationCode) {
        if (confirmationCode == null || confirmationCode.isBlank()) {
            return Optional.empty();
        }
        return complianceRequestRepository.findByConfirmationCode(confirmationCode.strip())
                .filter(req -> TYPE_DATA_DELETION.equals(req.getRequestType()))
                .map(req -> new DataDeletionStatus(
                        req.getConfirmationCode(),
                        req.getStatus(),
                        req.getAccountsAffected(),
                        req.getRequestedAt(),
                        req.getCompletedAt()
                ));
    }

    private void purgeAssociatedRecords(List<InstagramAccount> accounts) {
        for (InstagramAccount account : accounts) {
            Long accountId = account.getId();
            String igUserId = account.getIgUserId();
            if (accountId != null) {
                jdbcTemplate.update("DELETE FROM activity_logs WHERE instagram_account_id = ?", accountId);
                jdbcTemplate.update("DELETE FROM message_deliveries WHERE instagram_account_id = ?", accountId);
                jdbcTemplate.update("DELETE FROM instagram_webhook_events WHERE instagram_account_id = ?", accountId);
            }
            if (igUserId != null && !igUserId.isBlank()) {
                jdbcTemplate.update("DELETE FROM activity_logs WHERE ig_account_id = ?", igUserId);
                jdbcTemplate.update("DELETE FROM message_deliveries WHERE ig_account_id = ?", igUserId);
                jdbcTemplate.update("DELETE FROM instagram_webhook_events WHERE ig_account_id = ?", igUserId);
            }
        }
    }

    private void evictCaches(List<InstagramAccount> accounts) {
        for (InstagramAccount account : accounts) {
            if (account.getId() != null) {
                if (ruleCache != null) {
                    ruleCache.evict(account.getId());
                }
                if (mediaCache != null) {
                    mediaCache.evictAccount(account.getId());
                }
            }
        }
    }
}
