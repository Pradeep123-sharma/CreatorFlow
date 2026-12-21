package com.autodm.service;

import com.autodm.repository.ActivityLogRepository;
import com.autodm.repository.FollowGateSessionRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;
import com.autodm.repository.MonthlyDmUsageAlertRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;


@Slf4j
@Service
public class DataRetentionService {

    private static final int MAX_BATCHES_PER_RUN = 20;

    private final InstagramWebhookEventRepository eventRepository;
    private final MessageDeliveryRepository deliveryRepository;
    private final ActivityLogRepository activityLogRepository;
    private final FollowGateSessionRepository followGateSessionRepository;
    private final MonthlyDmUsageAlertRepository usageAlertRepository;
    private final JdbcTemplate jdbcTemplate;
    private final boolean retentionEnabled;
    private final int webhookEventsDays;
    private final int deliveriesDays;
    private final int activityLogsDays;
    private final int followGateSessionsDays;
    private final int usageAlertsDays;
    private final int batchSize;
    private final String appRole;

    public DataRetentionService(
            InstagramWebhookEventRepository eventRepository,
            MessageDeliveryRepository deliveryRepository,
            JdbcTemplate jdbcTemplate,
            boolean retentionEnabled,
            int webhookEventsDays,
            int deliveriesDays,
            int batchSize,
            String appRole
    ) {
        this(
                eventRepository,
                deliveryRepository,
                null,
                null,
                null,
                jdbcTemplate,
                retentionEnabled,
                webhookEventsDays,
                deliveriesDays,
                90,
                30,
                365,
                batchSize,
                appRole
        );
    }

    @Autowired
    public DataRetentionService(
            InstagramWebhookEventRepository eventRepository,
            MessageDeliveryRepository deliveryRepository,
            ActivityLogRepository activityLogRepository,
            FollowGateSessionRepository followGateSessionRepository,
            MonthlyDmUsageAlertRepository usageAlertRepository,
            JdbcTemplate jdbcTemplate,
            @Value("${app.retention.enabled:true}") boolean retentionEnabled,
            @Value("${app.retention.webhook-events-days:30}") int webhookEventsDays,
            @Value("${app.retention.deliveries-days:90}") int deliveriesDays,
            @Value("${app.retention.activity-logs-days:90}") int activityLogsDays,
            @Value("${app.retention.follow-gate-sessions-days:30}") int followGateSessionsDays,
            @Value("${app.retention.usage-alerts-days:365}") int usageAlertsDays,
            @Value("${app.retention.batch-size:1000}") int batchSize,
            @Value("${app.role:all}") String appRole
    ) {
        this.eventRepository = eventRepository;
        this.deliveryRepository = deliveryRepository;
        this.activityLogRepository = activityLogRepository;
        this.followGateSessionRepository = followGateSessionRepository;
        this.usageAlertRepository = usageAlertRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.retentionEnabled = retentionEnabled;
        this.webhookEventsDays = Math.max(0, webhookEventsDays);
        this.deliveriesDays = Math.max(0, deliveriesDays);
        this.activityLogsDays = Math.max(0, activityLogsDays);
        this.followGateSessionsDays = Math.max(0, followGateSessionsDays);
        this.usageAlertsDays = Math.max(0, usageAlertsDays);
        this.batchSize = Math.max(1, batchSize);
        this.appRole = appRole;
    }

    @Scheduled(
            cron = "${app.retention.cron:0 0 */6 * * *}",
            zone = "${app.timezone:Asia/Kolkata}"
    )
    public void cleanupExpiredRecords() {
        if (!retentionEnabled || "web".equalsIgnoreCase(appRole != null ? appRole.strip() : "")) {
            return;
        }

        int deletedEvents = 0;
        if (webhookEventsDays > 0) {
            deletedEvents = deleteInBatches(() ->
                    eventRepository.deleteExpiredTerminalEvents(webhookEventsDays, batchSize));
        }

        int deletedDeliveries = 0;
        if (deliveriesDays > 0) {
            deletedDeliveries = deleteInBatches(() ->
                    deliveryRepository.deleteExpiredTerminalDeliveries(deliveriesDays, batchSize));
        }

        int deletedActivityLogs = 0;
        if (activityLogRepository != null && activityLogsDays > 0) {
            deletedActivityLogs = deleteInBatches(() ->
                    activityLogRepository.deleteExpiredActivityLogs(activityLogsDays, batchSize));
        }

        int expiredFollowGates = 0;
        int deletedFollowGates = 0;
        if (followGateSessionRepository != null) {
            expiredFollowGates = deleteInBatches(() ->
                    followGateSessionRepository.expireOverdueSessions(batchSize));
            if (followGateSessionsDays > 0) {
                deletedFollowGates = deleteInBatches(() ->
                        followGateSessionRepository.deleteExpiredSessions(followGateSessionsDays, batchSize));
            }
        }

        int deletedUsageAlerts = 0;
        if (usageAlertRepository != null && usageAlertsDays > 0) {
            deletedUsageAlerts = deleteInBatches(() ->
                    usageAlertRepository.deleteExpiredAlerts(usageAlertsDays, batchSize));
        }

        if (followGateSessionsDays > 0) {
            deleteInBatches(() -> jdbcTemplate.update(
                    "DELETE FROM follow_gate_receipts WHERE created_at < CURRENT_TIMESTAMP - INTERVAL ? DAY LIMIT ?",
                    Math.max(7, followGateSessionsDays), batchSize));
        }

        int deletedRateLimits = deleteInBatches(() -> jdbcTemplate.update(
                "DELETE FROM auth_rate_limits WHERE expires_at < CURRENT_TIMESTAMP LIMIT ?",
                batchSize
        ));

        int deletedAuthTokens = deleteInBatches(() -> jdbcTemplate.update(
                "DELETE FROM auth_action_tokens WHERE expires_at < CURRENT_TIMESTAMP LIMIT ?",
                batchSize
        ));

        if (deletedEvents > 0 || deletedDeliveries > 0 || deletedActivityLogs > 0
                || expiredFollowGates > 0 || deletedFollowGates > 0
                || deletedUsageAlerts > 0 || deletedRateLimits > 0
                || deletedAuthTokens > 0) {
            log.info(
                    "Data retention cleanup finished: webhookEvents={}, deliveries={}, activityLogs={}, expiredFollowGates={}, deletedFollowGates={}, usageAlerts={}, rateLimits={}, authTokens={}",
                    deletedEvents, deletedDeliveries, deletedActivityLogs,
                    expiredFollowGates, deletedFollowGates, deletedUsageAlerts, deletedRateLimits, deletedAuthTokens
            );
        }
    }

    private int deleteInBatches(java.util.function.IntSupplier batchDeleter) {
        int totalDeleted = 0;
        for (int i = 0; i < MAX_BATCHES_PER_RUN; i++) {
            int deleted = batchDeleter.getAsInt();
            totalDeleted += deleted;
            if (deleted < batchSize) {
                break;
            }
        }
        return totalDeleted;
    }
}
