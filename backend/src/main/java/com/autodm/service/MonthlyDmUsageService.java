package com.autodm.service;

import com.autodm.dto.AccountMonthlyDmUsageResponse;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.MonthlyDmUsage;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.MonthlyDmUsageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class MonthlyDmUsageService {

    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

    private final MonthlyDmUsageRepository usageRepository;
    private final InstagramAccountRepository accountRepository;
    private final MonthlyDmUsageAlertService usageAlertService;
    private final Clock clock;

    public MonthlyDmUsageService(
            MonthlyDmUsageRepository usageRepository,
            InstagramAccountRepository accountRepository
    ) {
        this(usageRepository, accountRepository, null, Clock.system(INDIA_ZONE));
    }

    public MonthlyDmUsageService(
            MonthlyDmUsageRepository usageRepository,
            InstagramAccountRepository accountRepository,
            Clock clock
    ) {
        this(usageRepository, accountRepository, null, clock);
    }

    @Autowired
    public MonthlyDmUsageService(
            MonthlyDmUsageRepository usageRepository,
            InstagramAccountRepository accountRepository,
            MonthlyDmUsageAlertService usageAlertService
    ) {
        this(usageRepository, accountRepository, usageAlertService, Clock.system(INDIA_ZONE));
    }

    MonthlyDmUsageService(
            MonthlyDmUsageRepository usageRepository,
            InstagramAccountRepository accountRepository,
            MonthlyDmUsageAlertService usageAlertService,
            Clock clock
    ) {
        this.usageRepository = usageRepository;
        this.accountRepository = accountRepository;
        this.usageAlertService = usageAlertService;
        this.clock = clock;
    }

    public String currentMonth() {
        return YearMonth.now(clock).toString();
    }

    @Transactional
    public void incrementForDelivery(Long deliveryId) {
        if (deliveryId == null || deliveryId <= 0) {
            return;
        }
        String month = currentMonth();
        try {
            usageRepository.incrementForDelivery(deliveryId, month);
            if (usageAlertService != null) {
                usageRepository.findUserIdByDeliveryId(deliveryId)
                        .ifPresent(userId -> triggerUsageAlertAfterCommit(userId, month));
            }
        } catch (RuntimeException ex) {
            log.warn("Failed to increment monthly DM usage for deliveryId={}: {}",
                    deliveryId, ex.getMessage());
        }
    }

    @Transactional
    public void incrementForAccount(Long userId, Long instagramAccountId) {
        if (userId == null || instagramAccountId == null) {
            return;
        }
        String month = currentMonth();
        try {
            usageRepository.incrementForAccount(userId, instagramAccountId, month);
            if (usageAlertService != null) {
                triggerUsageAlertAfterCommit(userId, month);
            }
        } catch (RuntimeException ex) {
            log.warn("Failed to increment monthly DM usage for accountId={}: {}",
                    instagramAccountId, ex.getMessage());
        }
    }

    private void triggerUsageAlertAfterCommit(Long userId, String month) {
        Runnable check = () -> usageAlertService.checkAndSendThresholdAlerts(userId, month);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    check.run();
                }
            });
        } else {
            check.run();
        }
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> getSentCountMapForUser(Long userId) {
        if (userId == null) {
            return Map.of();
        }
        String month = currentMonth();
        List<MonthlyDmUsage> rows = usageRepository.findAllByUserIdAndUsageMonth(userId, month);
        Map<Long, Long> counts = new HashMap<>();
        for (MonthlyDmUsage row : rows) {
            if (row.getInstagramAccountId() != null) {
                counts.put(row.getInstagramAccountId(), row.getSentCount());
            }
        }
        return counts;
    }

    @Transactional(readOnly = true)
    public long getTotalSentCountForUser(Long userId) {
        if (userId == null) {
            return 0L;
        }
        String month = currentMonth();
        long dbTotal = usageRepository.sumSentCountByUserIdAndUsageMonth(userId, month);
        long connectedTotal = getSentCountMapForUser(userId).values().stream()
                .mapToLong(Long::longValue)
                .sum();
        return Math.max(dbTotal, connectedTotal);
    }

    @Transactional
    public void relinkAccountUsage(Long userId, String igUserId, Long instagramAccountId) {
        if (userId == null || igUserId == null || igUserId.isBlank() || instagramAccountId == null) {
            return;
        }
        usageRepository.relinkAccountUsage(userId, igUserId.strip(), instagramAccountId);
    }

    @Transactional(readOnly = true)
    public List<AccountMonthlyDmUsageResponse> getMonthlyUsageByAccount(Long userId) {
        if (userId == null) {
            return List.of();
        }
        String month = currentMonth();
        Map<Long, Long> countByAccount = getSentCountMapForUser(userId);
        List<InstagramAccount> accounts = accountRepository.findAllByUserId(userId);

        return accounts.stream()
                .map(account -> new AccountMonthlyDmUsageResponse(
                        account.getId(),
                        account.getIgUserId(),
                        account.getUsername(),
                        month,
                        countByAccount.getOrDefault(account.getId(), 0L)
                ))
                .toList();
    }
}
