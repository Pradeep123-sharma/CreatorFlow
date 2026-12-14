package com.autodm.service;

import com.autodm.dto.EmailMessage;
import com.autodm.entity.User;
import com.autodm.repository.MonthlyDmUsageAlertRepository;
import com.autodm.repository.MonthlyDmUsageRepository;
import com.autodm.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigInteger;

@Slf4j
@Service
public class MonthlyDmUsageAlertService {

    public static final int THRESHOLD_80_PERCENT = 80;
    public static final int THRESHOLD_100_PERCENT = 100;

    private final MonthlyDmUsageRepository usageRepository;
    private final MonthlyDmUsageAlertRepository alertRepository;
    private final UserRepository userRepository;
    private final EmailTemplateService emailTemplateService;
    private final TransactionalEmailService emailService;
    private final TransactionTemplate requiresNewTransaction;
    private final boolean alertsEnabled;
    private final long monthlyDmLimit;

    @Autowired
    public MonthlyDmUsageAlertService(
            MonthlyDmUsageRepository usageRepository,
            MonthlyDmUsageAlertRepository alertRepository,
            UserRepository userRepository,
            EmailTemplateService emailTemplateService,
            TransactionalEmailService emailService,
            PlatformTransactionManager transactionManager,
            @Value("${app.usage.alerts.enabled:true}") boolean alertsEnabled,
            @Value("${app.usage.monthly-dm-limit:1000}") long monthlyDmLimit
    ) {
        this.usageRepository = usageRepository;
        this.alertRepository = alertRepository;
        this.userRepository = userRepository;
        this.emailTemplateService = emailTemplateService;
        this.emailService = emailService;
        this.alertsEnabled = alertsEnabled;
        this.monthlyDmLimit = Math.max(0L, monthlyDmLimit);

        if (transactionManager != null) {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.requiresNewTransaction = template;
        } else {
            this.requiresNewTransaction = null;
        }
    }

    MonthlyDmUsageAlertService(
            MonthlyDmUsageRepository usageRepository,
            MonthlyDmUsageAlertRepository alertRepository,
            UserRepository userRepository,
            EmailTemplateService emailTemplateService,
            TransactionalEmailService emailService,
            boolean alertsEnabled,
            long monthlyDmLimit
    ) {
        this(
                usageRepository,
                alertRepository,
                userRepository,
                emailTemplateService,
                emailService,
                null,
                alertsEnabled,
                monthlyDmLimit
        );
    }

    public long getMonthlyDmLimit() {
        return monthlyDmLimit;
    }

    public void checkAndSendThresholdAlerts(Long userId, String usageMonth) {
        if (!alertsEnabled || monthlyDmLimit <= 0 || userId == null || usageMonth == null || usageMonth.isBlank()) {
            return;
        }

        try {
            long totalSent = usageRepository.sumSentCountByUserIdAndUsageMonth(userId, usageMonth);
            if (!hasReachedThreshold(totalSent, monthlyDmLimit, THRESHOLD_80_PERCENT)) {
                return;
            }

            tryTriggerThreshold(userId, usageMonth, THRESHOLD_80_PERCENT, totalSent);
            if (hasReachedThreshold(totalSent, monthlyDmLimit, THRESHOLD_100_PERCENT)) {
                tryTriggerThreshold(userId, usageMonth, THRESHOLD_100_PERCENT, totalSent);
            }
        } catch (RuntimeException ex) {
            log.warn("Failed checking monthly DM usage alerts for userId={} month={}: {}",
                    userId, usageMonth, ex.getMessage());
        }
    }

    private void tryTriggerThreshold(Long userId, String usageMonth, int thresholdPercent, long totalSent) {
        if (alertRepository.existsByUserIdAndUsageMonthAndThresholdPercent(userId, usageMonth, thresholdPercent)) {
            return;
        }

        String recipientEmail = userRepository.findById(userId)
                .map(User::getEmail)
                .filter(email -> email != null && !email.isBlank())
                .orElse(null);
        if (recipientEmail == null) {
            return;
        }

        boolean claimed = claimThreshold(userId, usageMonth, thresholdPercent, totalSent);
        if (!claimed) {
            return;
        }

        EmailMessage message = emailTemplateService.renderMonthlyUsageAlert(
                recipientEmail,
                thresholdPercent,
                totalSent,
                monthlyDmLimit,
                usageMonth
        );

        boolean sent = emailService.send(message);
        if (!sent) {
            releaseClaim(userId, usageMonth, thresholdPercent);
        }
    }

    private boolean claimThreshold(Long userId, String usageMonth, int thresholdPercent, long totalSent) {
        if (requiresNewTransaction != null) {
            Integer result = requiresNewTransaction.execute(status ->
                    alertRepository.claimThresholdAlert(userId, usageMonth, thresholdPercent, totalSent, monthlyDmLimit));
            return result != null && result == 1;
        }
        return alertRepository.claimThresholdAlert(userId, usageMonth, thresholdPercent, totalSent, monthlyDmLimit) == 1;
    }

    private void releaseClaim(Long userId, String usageMonth, int thresholdPercent) {
        try {
            if (requiresNewTransaction != null) {
                requiresNewTransaction.executeWithoutResult(status ->
                        alertRepository.deleteClaim(userId, usageMonth, thresholdPercent));
            } else {
                alertRepository.deleteClaim(userId, usageMonth, thresholdPercent);
            }
        } catch (RuntimeException ex) {
            log.warn("Failed releasing monthly DM usage alert claim for userId={} month={} threshold={}: {}",
                    userId, usageMonth, thresholdPercent, ex.getMessage());
        }
    }

    static boolean hasReachedThreshold(long totalSent, long monthlyLimit, int thresholdPercent) {
        if (monthlyLimit <= 0 || totalSent <= 0) {
            return false;
        }
        BigInteger lhs = BigInteger.valueOf(totalSent).multiply(BigInteger.valueOf(100));
        BigInteger rhs = BigInteger.valueOf(monthlyLimit).multiply(BigInteger.valueOf(thresholdPercent));
        return lhs.compareTo(rhs) >= 0;
    }
}
