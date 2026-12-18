package com.autodm.service;

import com.autodm.dto.PrivateReplyExecutionResult;
import com.autodm.enums.ActivityEventType;
import com.autodm.repository.InstagramWebhookEventRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
public class InstagramWebhookWorker {

    private final InstagramWebhookEventRepository eventRepository;
    private final PrivateReplyExecutionService executionService;
    private final WebhookEventClaimService claimService;
    private final ActivityLogService activityLogService;
    private final UsageQuotaService usageQuotaService;
    private final String workerId = "worker-" + UUID.randomUUID().toString().substring(0, 8);
    private final ExecutorService executorService;
    private final Semaphore concurrencyLimiter;
    private final int batchSize;
    private final int leaseSeconds;
    private final int maxBatchesPerTick;
    private final int maxRetries;
    private final int retryBaseDelaySeconds;
    private final int retryMaxDelaySeconds;

    @Value("${meta.messaging.enabled:false}")
    private boolean messagingEnabled;

    @Value("${meta.worker.enabled:false}")
    private boolean workerEnabled;

    @Value("${app.role:all}")
    private String appRole = "all";

    public InstagramWebhookWorker(
            WebhookEventClaimService claimService,
            InstagramWebhookEventRepository eventRepository,
            PrivateReplyExecutionService executionService,
            int batchSize,
            int concurrency,
            int leaseSeconds,
            int maxBatchesPerTick
    ) {
        this(claimService, eventRepository, executionService, null, batchSize, concurrency,
                leaseSeconds, maxBatchesPerTick, true, 5, 15, 300);
    }

    public InstagramWebhookWorker(
            WebhookEventClaimService claimService,
            InstagramWebhookEventRepository eventRepository,
            PrivateReplyExecutionService executionService,
            ActivityLogService activityLogService,
            int batchSize,
            int concurrency,
            int leaseSeconds,
            int maxBatchesPerTick,
            boolean virtualThreads,
            int maxRetries,
            int retryBaseDelaySeconds,
            int retryMaxDelaySeconds
    ) {
        this(
                claimService,
                eventRepository,
                executionService,
                activityLogService,
                null,
                batchSize,
                concurrency,
                leaseSeconds,
                maxBatchesPerTick,
                virtualThreads,
                maxRetries,
                retryBaseDelaySeconds,
                retryMaxDelaySeconds
        );
    }

    @Autowired
    public InstagramWebhookWorker(
            WebhookEventClaimService claimService,
            InstagramWebhookEventRepository eventRepository,
            PrivateReplyExecutionService executionService,
            ActivityLogService activityLogService,
            UsageQuotaService usageQuotaService,
            @Value("${meta.worker.batch-size:50}") int batchSize,
            @Value("${meta.worker.concurrency:20}") int concurrency,
            @Value("${meta.worker.lease-seconds:120}") int leaseSeconds,
            @Value("${meta.worker.max-batches-per-tick:5}") int maxBatchesPerTick,
            @Value("${meta.worker.virtual-threads:true}") boolean virtualThreads,
            @Value("${meta.worker.max-retries:5}") int maxRetries,
            @Value("${meta.worker.retry-base-delay-seconds:15}") int retryBaseDelaySeconds,
            @Value("${meta.worker.retry-max-delay-seconds:300}") int retryMaxDelaySeconds
    ) {
        this.claimService = claimService;
        this.eventRepository = eventRepository;
        this.executionService = executionService;
        this.activityLogService = activityLogService;
        this.usageQuotaService = usageQuotaService;
        this.batchSize = Math.max(1, batchSize);
        this.leaseSeconds = Math.max(10, leaseSeconds);
        this.maxBatchesPerTick = Math.max(1, maxBatchesPerTick);
        this.maxRetries = Math.max(0, maxRetries);
        this.retryBaseDelaySeconds = Math.max(1, retryBaseDelaySeconds);
        this.retryMaxDelaySeconds = Math.max(this.retryBaseDelaySeconds, retryMaxDelaySeconds);

        int poolSize = Math.max(1, concurrency);
        this.concurrencyLimiter = new Semaphore(poolSize);

        if (poolSize > 1) {
            if (virtualThreads) {
                ThreadFactory factory = Thread.ofVirtual()
                        .name("webhook-worker-", 1)
                        .factory();
                this.executorService = Executors.newThreadPerTaskExecutor(factory);
            } else {
                AtomicInteger threadCounter = new AtomicInteger(1);
                this.executorService = Executors.newFixedThreadPool(poolSize, runnable -> {
                    Thread thread = new Thread(runnable, "webhook-worker-" + threadCounter.getAndIncrement());
                    thread.setDaemon(true);
                    return thread;
                });
            }
        } else {
            this.executorService = null;
        }
    }

    @Scheduled(fixedDelayString = "${meta.worker.fixed-delay-ms:1000}")
    public void processPendingEvents() {
        if (!workerEnabled || !messagingEnabled || !isWorkerRoleActive()) {
            return;
        }

        for (int batch = 0; batch < maxBatchesPerTick; batch++) {
            List<Long> eventIds = claimService.claimPendingBatch(batchSize, leaseSeconds, workerId);
            if (eventIds.isEmpty()) {
                break;
            }
            processBatch(eventIds);
            if (eventIds.size() < batchSize) {
                break;
            }
        }
    }

    private boolean isWorkerRoleActive() {
        return appRole == null || !"web".equalsIgnoreCase(appRole.strip());
    }

    private void processBatch(List<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return;
        }

        if (executorService == null || eventIds.size() == 1) {
            for (Long eventId : eventIds) {
                processSingleEvent(eventId);
            }
            return;
        }

        List<CompletableFuture<Void>> futures = eventIds.stream()
                .map(eventId -> CompletableFuture.runAsync(() -> runWithConcurrencyLimit(eventId), executorService))
                .toList();

        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
    }

    private void runWithConcurrencyLimit(Long eventId) {
        try {
            concurrencyLimiter.acquire();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return;
        }
        try {
            processSingleEvent(eventId);
        } finally {
            concurrencyLimiter.release();
        }
    }

    private void processSingleEvent(Long eventId) {
        try {
            PrivateReplyExecutionResult result = executionService.executePrivateReply(eventId);

            switch (result.status()) {
                case "SENT", "AWAITING_FOLLOW" -> {
                    eventRepository.completeEvent(eventId, "PROCESSED");
                    log.info("Webhook event {} completed: {} - {}", eventId, result.status(), result.reason());
                }
                case "SKIPPED" -> {
                    eventRepository.completeEvent(eventId, "SKIPPED");
                    if ("SELF_COMMENT".equals(result.reason())) {
                        log.info("Webhook event {} completed: SKIPPED - SELF_COMMENT (own account comment or bot public reply ignored)", eventId);
                    } else {
                        log.info("Webhook event {} completed: {} - {}", eventId, result.status(), result.reason());
                    }
                }
                case "BLOCKED" -> {
                    if (isRetryablePreSendReason(result.reason())) {
                        retryOrFail(eventId, result.reason());
                    } else {
                        eventRepository.completeEvent(eventId, "FAILED");
                        releaseQuotaForFailedEvent(eventId);
                        recordWorkerFailure(eventId, result.reason());
                        log.info("Webhook event {} completed: {} - {}", eventId, result.status(), result.reason());
                    }
                }
                default -> {

                    eventRepository.completeEvent(eventId, "FAILED");
                    log.info("Webhook event {} completed: {} - {}", eventId, result.status(), result.reason());
                }
            }
        } catch (RuntimeException exception) {
            log.error("Webhook event {} processing failed: {}", eventId, exception.getClass().getSimpleName());
            retryOrFail(eventId, "WORKER_EXECUTION_ERROR");
        }
    }

    private void retryOrFail(Long eventId, String errorCode) {
        String sanitizedError = sanitizeErrorCode(errorCode);
        if (maxRetries <= 0) {
            eventRepository.completeEvent(eventId, "FAILED");
            releaseQuotaForFailedEvent(eventId);
            recordWorkerFailure(eventId, sanitizedError);
            return;
        }

        Integer existingRetries = eventRepository.findRetryCountById(eventId);
        int currentRetryCount = existingRetries != null ? Math.max(0, existingRetries) : 0;
        int delaySeconds = computeBackoffSeconds(currentRetryCount);

        int scheduled = eventRepository.scheduleRetry(eventId, delaySeconds, sanitizedError, maxRetries);
        if (scheduled == 1) {
            log.warn("Webhook event {} scheduled for retry #{} in {}s (reason={})",
                    eventId, currentRetryCount + 1, delaySeconds, sanitizedError);
        } else {
            eventRepository.completeEvent(eventId, "FAILED");
            releaseQuotaForFailedEvent(eventId);
            recordWorkerFailure(eventId, sanitizedError);
            log.error("Webhook event {} marked FAILED after exhausting {} retries (reason={})",
                    eventId, maxRetries, sanitizedError);
        }
    }

    private void releaseQuotaForFailedEvent(Long eventId) {
        if (usageQuotaService == null || eventId == null || eventId <= 0) {
            return;
        }
        try {
            usageQuotaService.releaseReservedForWebhookEvent(eventId);
        } catch (RuntimeException ex) {
            log.warn("Failed to release quota reservation for failed eventId={}: {}",
                    eventId, ex.getMessage());
        }
    }

    private void recordWorkerFailure(Long eventId, String reason) {
        if (activityLogService != null) {
            activityLogService.recordForWebhookEvent(eventId, ActivityEventType.FAILED, reason);
        }
    }

    int computeBackoffSeconds(int currentRetryCount) {
        long multiplier = 1L << Math.min(currentRetryCount, 10);
        long base = Math.min(retryMaxDelaySeconds, (long) retryBaseDelaySeconds * multiplier);
        int jitterRange = (int) Math.max(1L, base / 5L);
        int jitter = ThreadLocalRandom.current().nextInt(jitterRange + 1);
        return (int) Math.min(retryMaxDelaySeconds, base + jitter);
    }

    static boolean isRetryablePreSendReason(String reason) {
        if (reason == null) {
            return false;
        }
        return "COMMENT_HTTP_429".equals(reason)
                || "META_HTTP_429".equals(reason)
                || "ACCOUNT_RATE_LIMITED".equals(reason)
                || "META_COMMENT_VERIFICATION_FAILED".equals(reason)
                || "ACCESS_TOKEN_RETRIEVAL_FAILED".equals(reason)
                || reason.matches("COMMENT_HTTP_5[0-9]{2}");
    }

    private static String sanitizeErrorCode(String reason) {
        if (reason != null && reason.matches("[A-Z0-9_]{1,100}")) {
            return reason;
        }
        return "TRANSIENT_EXECUTION_ERROR";
    }

    @PreDestroy
    void shutdownExecutor() {
        if (executorService != null) {
            executorService.shutdown();
        }
    }
}
