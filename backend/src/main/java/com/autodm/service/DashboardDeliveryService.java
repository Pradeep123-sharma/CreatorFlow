package com.autodm.service;

import com.autodm.dto.AccountMonthlyDmUsageResponse;
import com.autodm.dto.DashboardSummaryResponse;
import com.autodm.dto.MessageDeliveryResponse;
import com.autodm.dto.PagedResponse;
import com.autodm.entity.MessageDelivery;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;
import com.autodm.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardDeliveryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final UserRepository userRepository;
    private final InstagramAccountRepository accountRepository;
    private final AutomationRuleRepository ruleRepository;
    private final InstagramWebhookEventRepository eventRepository;
    private final MessageDeliveryRepository deliveryRepository;
    private final MonthlyDmUsageService monthlyDmUsageService;

    public DashboardDeliveryService(
            UserRepository userRepository,
            InstagramAccountRepository accountRepository,
            AutomationRuleRepository ruleRepository,
            InstagramWebhookEventRepository eventRepository,
            MessageDeliveryRepository deliveryRepository
    ) {
        this(userRepository, accountRepository, ruleRepository, eventRepository, deliveryRepository, null);
    }

    @Autowired
    public DashboardDeliveryService(
            UserRepository userRepository,
            InstagramAccountRepository accountRepository,
            AutomationRuleRepository ruleRepository,
            InstagramWebhookEventRepository eventRepository,
            MessageDeliveryRepository deliveryRepository,
            MonthlyDmUsageService monthlyDmUsageService
    ) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.ruleRepository = ruleRepository;
        this.eventRepository = eventRepository;
        this.deliveryRepository = deliveryRepository;
        this.monthlyDmUsageService = monthlyDmUsageService;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getDashboardSummary(String email) {
        Long userId = getUserId(email);

        long connectedAccountsCount = accountRepository.countByUserId(userId);
        var ruleStats = ruleRepository.countRuleStatsByUserId(userId);
        long totalRulesCount = ruleStats != null ? ruleStats.getTotalRules() : 0L;
        long activeRulesCount = ruleStats != null ? ruleStats.getActiveRules() : 0L;

        Map<WebhookEventStatus, Long> eventCounts = new EnumMap<>(WebhookEventStatus.class);
        for (var row : eventRepository.countGroupedByStatusForUser(userId)) {
            if (row.getStatus() != null) {
                eventCounts.put(row.getStatus(), row.getTotal());
            }
        }
        long processedWebhookEventsCount = eventCounts.getOrDefault(WebhookEventStatus.PROCESSED, 0L);
        long skippedWebhookEventsCount = eventCounts.getOrDefault(WebhookEventStatus.SKIPPED, 0L);
        long failedWebhookEventsCount = eventCounts.getOrDefault(WebhookEventStatus.FAILED, 0L);
        long pendingWebhookEventsCount = eventCounts.getOrDefault(WebhookEventStatus.PENDING, 0L)
                + eventCounts.getOrDefault(WebhookEventStatus.PROCESSING, 0L);
        long totalWebhookEventsCount = processedWebhookEventsCount
                + skippedWebhookEventsCount
                + failedWebhookEventsCount
                + pendingWebhookEventsCount;

        Map<MessageDeliveryStatus, Long> deliveryCounts = new EnumMap<>(MessageDeliveryStatus.class);
        for (var row : deliveryRepository.countGroupedByStatusForUser(userId)) {
            if (row.getStatus() != null) {
                deliveryCounts.put(row.getStatus(), row.getTotal());
            }
        }
        long acceptedRepliesCount = deliveryCounts.getOrDefault(MessageDeliveryStatus.SENT, 0L);
        long failedDeliveriesCount = deliveryCounts.getOrDefault(MessageDeliveryStatus.FAILED, 0L);
        long unknownDeliveriesCount = deliveryCounts.getOrDefault(MessageDeliveryStatus.UNKNOWN, 0L);
        long skippedDeliveriesCount = deliveryCounts.getOrDefault(MessageDeliveryStatus.SKIPPED, 0L);
        long pendingDeliveriesCount = deliveryCounts.getOrDefault(MessageDeliveryStatus.PENDING, 0L)
                + deliveryCounts.getOrDefault(MessageDeliveryStatus.PROCESSING, 0L)
                + deliveryCounts.getOrDefault(MessageDeliveryStatus.AWAITING_FOLLOW, 0L);

        List<MessageDeliveryResponse> recentDeliveries = deliveryRepository
                .findHistoryForUser(userId, null, null, null, PageRequest.of(0, 5))
                .getContent()
                .stream()
                .map(this::toResponse)
                .toList();

        String currentMonth = monthlyDmUsageService != null
                ? monthlyDmUsageService.currentMonth()
                : YearMonth.now(ZoneId.of("Asia/Kolkata")).toString();
        List<AccountMonthlyDmUsageResponse> monthlyUsageByAccount = monthlyDmUsageService != null
                ? monthlyDmUsageService.getMonthlyUsageByAccount(userId)
                : List.of();
        long monthlyDmCount = monthlyDmUsageService != null
                ? monthlyDmUsageService.getTotalSentCountForUser(userId)
                : 0L;

        return new DashboardSummaryResponse(
                connectedAccountsCount,
                totalRulesCount,
                activeRulesCount,
                totalWebhookEventsCount,
                processedWebhookEventsCount,
                skippedWebhookEventsCount,
                failedWebhookEventsCount,
                pendingWebhookEventsCount,
                acceptedRepliesCount,
                failedDeliveriesCount,
                unknownDeliveriesCount,
                skippedDeliveriesCount,
                pendingDeliveriesCount,
                recentDeliveries,
                currentMonth,
                monthlyDmCount,
                monthlyUsageByAccount
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<MessageDeliveryResponse> getDeliveryHistory(
            String email,
            MessageDeliveryStatus status,
            Long accountId,
            String search,
            int page,
            int size
    ) {
        Long userId = getUserId(email);

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.strip();
        if (normalizedSearch != null && normalizedSearch.length() > 100) {
            normalizedSearch = normalizedSearch.substring(0, 100);
        }

        if (accountId != null && accountId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Instagram account ID");
        }

        Page<MessageDelivery> result = deliveryRepository.findHistoryForUser(
                userId,
                status,
                accountId,
                normalizedSearch,
                PageRequest.of(safePage, safeSize)
        );

        return new PagedResponse<>(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }

    private Long getUserId(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"))
                .getId();
    }

    private MessageDeliveryResponse toResponse(MessageDelivery delivery) {
        var account = delivery.getInstagramAccount();
        var rule = delivery.getAutomationRule();
        var replyVariant = delivery.getReplyVariant();
        var dmCard = delivery.getDmCard();
        var event = delivery.getWebhookEvent();

        return new MessageDeliveryResponse(
                delivery.getId(),
                account != null ? account.getId() : null,
                account != null ? account.getUsername() : null,
                delivery.getIgAccountId(),
                rule != null ? rule.getId() : null,
                rule != null ? rule.getName() : null,
                replyVariant != null ? replyVariant.getId() : null,
                dmCard != null ? dmCard.getId() : null,
                delivery.getCommentId(),
                event != null ? event.getCommentText() : null,
                event != null ? event.getCommenterUsername() : null,
                event != null ? event.getMediaId() : null,
                delivery.getReplyMessage(),
                delivery.getDmCardPayload(),
                delivery.getStatus(),
                delivery.getAttemptCount(),
                delivery.getErrorCode(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt(),
                delivery.getSentAt()
        );
    }
}
