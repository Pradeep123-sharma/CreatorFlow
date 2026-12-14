package com.autodm.service;

import com.autodm.dto.AccountMonthlyDmUsageResponse;
import com.autodm.dto.ActivityFeedResponse;
import com.autodm.dto.ActivityLogResponse;
import com.autodm.entity.ActivityLog;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.enums.ActivityEventType;
import com.autodm.repository.ActivityLogRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
public class ActivityLogService {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;

    private final ActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;
    private final InstagramWebhookEventRepository eventRepository;
    private final MonthlyDmUsageService monthlyDmUsageService;
    private final ActivitySseBroker sseBroker;

    @Autowired
    public ActivityLogService(
            ActivityLogRepository activityLogRepository,
            UserRepository userRepository,
            InstagramWebhookEventRepository eventRepository,
            MonthlyDmUsageService monthlyDmUsageService,
            ActivitySseBroker sseBroker
    ) {
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.monthlyDmUsageService = monthlyDmUsageService;
        this.sseBroker = sseBroker;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordInNewTransaction(
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String instagramUsername,
            Long automationRuleId,
            String ruleName,
            Long webhookEventId,
            String commentId,
            String commenterUsername,
            String commentText,
            ActivityEventType eventType,
            String details
    ) {
        record(
                userId,
                instagramAccountId,
                igAccountId,
                instagramUsername,
                automationRuleId,
                ruleName,
                webhookEventId,
                commentId,
                commenterUsername,
                commentText,
                eventType,
                details
        );
    }

    public void record(
            Long userId,
            Long instagramAccountId,
            String igAccountId,
            String instagramUsername,
            Long automationRuleId,
            String ruleName,
            Long webhookEventId,
            String commentId,
            String commenterUsername,
            String commentText,
            ActivityEventType eventType,
            String details
    ) {
        if (userId == null || eventType == null) {
            return;
        }
        try {
            ActivityLog saved = activityLogRepository.saveAndFlush(ActivityLog.builder()
                    .userId(userId)
                    .instagramAccountId(instagramAccountId)
                    .igAccountId(truncate(igAccountId, 100))
                    .instagramUsername(truncate(instagramUsername, 255))
                    .automationRuleId(automationRuleId)
                    .ruleName(truncate(ruleName, 255))
                    .webhookEventId(webhookEventId)
                    .commentId(truncate(commentId, 100))
                    .commenterUsername(truncate(commenterUsername, 255))
                    .commentText(commentText)
                    .eventType(eventType)
                    .details(truncate(details, 500))
                    .build());

            ActivityLogResponse response = toResponse(saved);
            publishAfterCommit(userId, response, eventType == ActivityEventType.DM_SENT);
        } catch (RuntimeException ex) {
            log.warn("Failed to record activity log eventType={} userId={}: {}",
                    eventType, userId, ex.getMessage());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordForWebhookEvent(
            Long eventId,
            ActivityEventType eventType,
            String details
    ) {
        if (eventId == null || eventId <= 0 || eventType == null) {
            return;
        }
        try {
            InstagramWebhookEvent event = eventRepository.findById(eventId).orElse(null);
            if (event == null || event.getUser() == null) {
                return;
            }
            Long accountId = event.getInstagramAccount() != null ? event.getInstagramAccount().getId() : null;
            String igUsername = event.getInstagramAccount() != null ? event.getInstagramAccount().getUsername() : null;

            record(
                    event.getUser().getId(),
                    accountId,
                    event.getIgAccountId(),
                    igUsername,
                    null,
                    null,
                    event.getId(),
                    event.getCommentId(),
                    event.getCommenterUsername(),
                    event.getCommentText(),
                    eventType,
                    details
            );
        } catch (RuntimeException ex) {
            log.warn("Failed to record activity log from webhookEventId={} eventType={}: {}",
                    eventId, eventType, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public ActivityFeedResponse getActivityFeed(
            String email,
            Long sinceId,
            Long accountId,
            ActivityEventType eventType,
            int limit
    ) {
        Long userId = getUserId(email);
        if (accountId != null && accountId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Instagram account ID");
        }
        int safeLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        PageRequest pageable = PageRequest.of(0, safeLimit);

        List<ActivityLog> rows = (sinceId != null && sinceId > 0)
                ? activityLogRepository.findSinceForUser(userId, sinceId, accountId, eventType, pageable)
                : activityLogRepository.findRecentForUser(userId, accountId, eventType, pageable);

        List<ActivityLogResponse> items = rows.stream()
                .map(this::toResponse)
                .toList();

        long latestId = items.stream()
                .mapToLong(ActivityLogResponse::id)
                .max()
                .orElse(sinceId != null && sinceId > 0 ? sinceId : activityLogRepository.findMaxIdForUser(userId));

        List<AccountMonthlyDmUsageResponse> usageByAccount = monthlyDmUsageService.getMonthlyUsageByAccount(userId);
        long totalMonthlyDms = usageByAccount.stream()
                .mapToLong(AccountMonthlyDmUsageResponse::sentCount)
                .sum();

        return new ActivityFeedResponse(
                items,
                latestId,
                monthlyDmUsageService.currentMonth(),
                totalMonthlyDms,
                usageByAccount
        );
    }

    @Transactional(readOnly = true)
    public Long getUserId(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"))
                .getId();
    }

    private void publishAfterCommit(Long userId, ActivityLogResponse response, boolean includeUsage) {
        Runnable task = () -> {
            sseBroker.publishActivity(userId, response);
            if (includeUsage) {
                try {
                    List<AccountMonthlyDmUsageResponse> usage = monthlyDmUsageService.getMonthlyUsageByAccount(userId);
                    long total = usage.stream().mapToLong(AccountMonthlyDmUsageResponse::sentCount).sum();
                    sseBroker.publishMonthlyUsage(userId, monthlyDmUsageService.currentMonth(), total, usage);
                } catch (RuntimeException ex) {
                    log.debug("Failed to publish monthly usage update for userId={}: {}", userId, ex.getMessage());
                }
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    private ActivityLogResponse toResponse(ActivityLog entity) {
        return new ActivityLogResponse(
                entity.getId(),
                entity.getInstagramAccountId(),
                entity.getInstagramUsername(),
                entity.getAutomationRuleId(),
                entity.getRuleName(),
                entity.getWebhookEventId(),
                entity.getCommentId(),
                entity.getCommenterUsername(),
                entity.getCommentText(),
                entity.getEventType(),
                entity.getDetails(),
                entity.getCreatedAt() != null ? entity.getCreatedAt() : Instant.now()
        );
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
