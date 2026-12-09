package com.autodm.service;

import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;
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
    private final JdbcTemplate jdbcTemplate;
    private final boolean retentionEnabled;
    private final int webhookEventsDays;
    private final int deliveriesDays;
    private final int batchSize;
    private final String appRole;

    @Autowired
    public DataRetentionService(
            InstagramWebhookEventRepository eventRepository,
            MessageDeliveryRepository deliveryRepository,
            JdbcTemplate jdbcTemplate,
            @Value("${app.retention.enabled:true}") boolean retentionEnabled,
            @Value("${app.retention.webhook-events-days:30}") int webhookEventsDays,
            @Value("${app.retention.deliveries-days:90}") int deliveriesDays,
            @Value("${app.retention.batch-size:1000}") int batchSize,
            @Value("${app.role:all}") String appRole
    ) {
        this.eventRepository = eventRepository;
        this.deliveryRepository = deliveryRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.retentionEnabled = retentionEnabled;
        this.webhookEventsDays = Math.max(0, webhookEventsDays);
        this.deliveriesDays = Math.max(0, deliveriesDays);
        this.batchSize = Math.max(1, batchSize);
        this.appRole = appRole;
    }

    @Scheduled(cron = "${app.retention.cron:0 0 */6 * * *}")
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

        int deletedRateLimits = deleteInBatches(() -> jdbcTemplate.update(
                "DELETE FROM auth_rate_limits WHERE expires_at < CURRENT_TIMESTAMP LIMIT ?",
                batchSize
        ));

        if (deletedEvents > 0 || deletedDeliveries > 0 || deletedRateLimits > 0) {
            log.info("Data retention cleanup finished: webhookEvents={}, deliveries={}, rateLimits={}",
                    deletedEvents, deletedDeliveries, deletedRateLimits);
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
