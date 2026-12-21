package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.PrivateReplyExecutionResult;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.dto.SelectedAutomationRule;
import com.autodm.enums.ActivityEventType;
import com.autodm.enums.FollowerCheckStatus;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.QuotaReservationOutcome;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;


@Slf4j
@Service
public class PrivateReplyExecutionService {

    private final PrivateReplyEligibilityService eligibilityService;
    private final AutomationRuleSelectionService selectionService;
    private final InstagramMessagingClient messagingClient;
    private final InstagramAccessTokenService accessTokenService;
    private final FinalPrivateReplyEligibilityService finalEligibilityService;
    private final MessageDeliveryReservationService reservationService;
    private final MessageDeliveryStatusService statusService;
    private final ObjectMapper objectMapper;
    private final AccountReplyRateLimiter accountRateLimiter;
    private final FollowGateService followGateService;
    private final ActivityLogService activityLogService;
    private final UsageQuotaService usageQuotaService;
    private final EntitlementService entitlementService;

    public PrivateReplyExecutionService(
            PrivateReplyEligibilityService eligibilityService,
            AutomationRuleSelectionService selectionService,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            FinalPrivateReplyEligibilityService finalEligibilityService,
            MessageDeliveryReservationService reservationService,
            MessageDeliveryStatusService statusService
    ) {
        this(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                JsonMapper.builder().build(),
                AccountReplyRateLimiter.unlimited(),
                null,
                null,
                null,
                null
        );
    }

    public PrivateReplyExecutionService(
            PrivateReplyEligibilityService eligibilityService,
            AutomationRuleSelectionService selectionService,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            FinalPrivateReplyEligibilityService finalEligibilityService,
            MessageDeliveryReservationService reservationService,
            MessageDeliveryStatusService statusService,
            ObjectMapper objectMapper
    ) {
        this(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                objectMapper,
                AccountReplyRateLimiter.unlimited(),
                null,
                null,
                null,
                null
        );
    }

    public PrivateReplyExecutionService(
            PrivateReplyEligibilityService eligibilityService,
            AutomationRuleSelectionService selectionService,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            FinalPrivateReplyEligibilityService finalEligibilityService,
            MessageDeliveryReservationService reservationService,
            MessageDeliveryStatusService statusService,
            ObjectMapper objectMapper,
            AccountReplyRateLimiter accountRateLimiter
    ) {
        this(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                objectMapper,
                accountRateLimiter,
                null,
                null
        );
    }

    public PrivateReplyExecutionService(
            PrivateReplyEligibilityService eligibilityService,
            AutomationRuleSelectionService selectionService,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            FinalPrivateReplyEligibilityService finalEligibilityService,
            MessageDeliveryReservationService reservationService,
            MessageDeliveryStatusService statusService,
            ObjectMapper objectMapper,
            AccountReplyRateLimiter accountRateLimiter,
            FollowGateService followGateService
    ) {
        this(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                objectMapper,
                accountRateLimiter,
                followGateService,
                null
        );
    }

    public PrivateReplyExecutionService(
            PrivateReplyEligibilityService eligibilityService,
            AutomationRuleSelectionService selectionService,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            FinalPrivateReplyEligibilityService finalEligibilityService,
            MessageDeliveryReservationService reservationService,
            MessageDeliveryStatusService statusService,
            ObjectMapper objectMapper,
            AccountReplyRateLimiter accountRateLimiter,
            FollowGateService followGateService,
            ActivityLogService activityLogService
    ) {
        this(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                objectMapper,
                accountRateLimiter,
                followGateService,
                activityLogService,
                null,
                null
        );
    }

    @Autowired
    public PrivateReplyExecutionService(
            PrivateReplyEligibilityService eligibilityService,
            AutomationRuleSelectionService selectionService,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            FinalPrivateReplyEligibilityService finalEligibilityService,
            MessageDeliveryReservationService reservationService,
            MessageDeliveryStatusService statusService,
            ObjectMapper objectMapper,
            AccountReplyRateLimiter accountRateLimiter,
            FollowGateService followGateService,
            ActivityLogService activityLogService,
            UsageQuotaService usageQuotaService,
            EntitlementService entitlementService
    ) {
        this.eligibilityService = eligibilityService;
        this.selectionService = selectionService;
        this.messagingClient = messagingClient;
        this.accessTokenService = accessTokenService;
        this.finalEligibilityService = finalEligibilityService;
        this.reservationService = reservationService;
        this.statusService = statusService;
        this.objectMapper = objectMapper;
        this.accountRateLimiter = accountRateLimiter;
        this.followGateService = followGateService;
        this.activityLogService = activityLogService;
        this.usageQuotaService = usageQuotaService;
        this.entitlementService = entitlementService;
    }

    public PrivateReplyExecutionResult executePrivateReply(Long eventId) {
        if (eventId == null || eventId <= 0) {
            return result(eventId, "SKIPPED", "INVALID_EVENT_ID");
        }

        if (!messagingClient.isMessagingEnabled()) {
            return result(eventId, "BLOCKED", "MESSAGING_DISABLED");
        }

        var eligibility = eligibilityService.evaluateById(eventId);
        if (!eligibility.eligible()) {
            return result(eventId, "SKIPPED", eligibility.reason());
        }

        var selectedRule = selectionService.selectRule(eventId);
        if (selectedRule.isEmpty()) {
            return result(eventId, "SKIPPED", "NO_MATCHING_RULE");
        }

        SelectedAutomationRule rule = selectedRule.get();
        recordRuleActivity(
                eventId,
                rule,
                ActivityEventType.MATCHED,
                rule.ruleName() != null ? "Matched rule: " + rule.ruleName() : "Matched automation rule #" + rule.ruleId()
        );
        boolean story = StoryReply.isStory(rule.commentId());
        if (story) {
            com.autodm.dto.PrivateReplyRequest.ofUser(rule.commenterId(), rule.replyMessage(), rule.dmCard());
        } else if (rule.dmCard() != null) {
            messagingClient.preparePrivateReply(rule.commentId(), rule.replyMessage(), rule.dmCard());
        } else {
            messagingClient.preparePrivateReply(rule.commentId(), rule.replyMessage());
        }

        String accessToken = fetchAccessToken(rule);
        if (accessToken == null) {
            return result(eventId, "BLOCKED", "ACCESS_TOKEN_RETRIEVAL_FAILED");
        }

        var finalEligibility = story ? eligibilityService.evaluateById(eventId)
                : checkFinalEligibility(rule, accessToken);
        if (!finalEligibility.eligible()) {
            return result(eventId, "BLOCKED", finalEligibility.reason());
        }

        long retryAfterSeconds = accountRateLimiter.checkAndConsume(rule.igAccountId());
        if (retryAfterSeconds > 0) {
            log.info("Per-account rate limit reached for igAccountId={} retryAfter={}s eventId={}",
                    rule.igAccountId(), retryAfterSeconds, eventId);
            return result(eventId, "BLOCKED", "ACCOUNT_RATE_LIMITED");
        }


        var reservedDelivery = rule.dmCardId() != null
                ? reservationService.reserveDelivery(
                        eventId,
                        rule.ruleId(),
                        null,
                        rule.dmCardId(),
                        rule.igAccountId(),
                        rule.commentId(),
                        rule.replyMessage(),
                        serializeDmCard(rule.dmCard())
                )
                : reservationService.reserveDelivery(
                        eventId,
                        rule.ruleId(),
                        rule.replyVariantId(),
                        rule.igAccountId(),
                        rule.commentId(),
                        rule.replyMessage()
                );
        if (reservedDelivery.isEmpty()) {
            return result(eventId, "SKIPPED", "DELIVERY_NOT_RESERVED");
        }

        Long deliveryId = reservedDelivery.get();
        if (!reservationService.claimDelivery(deliveryId)) {
            return new PrivateReplyExecutionResult(eventId, deliveryId, "BLOCKED", "DELIVERY_CLAIM_REJECTED");
        }


        if (hasRuleChanged(eventId, rule)) {
            return skipClaimedDelivery(eventId, deliveryId, "AUTOMATION_RULE_CHANGED");
        }

        if (!messagingClient.isMessagingEnabled()) {
            return skipClaimedDelivery(eventId, deliveryId, "MESSAGING_DISABLED");
        }

        if (rule.followGateEnabled() && (followGateService == null
                || !isFeatureAllowed(rule.userId(), PlanFeatureKey.FOLLOW_GATE))) {
            return skipClaimedDelivery(eventId, deliveryId, "FOLLOW_GATE_NOT_INCLUDED");
        }

        if (usageQuotaService != null) {
            QuotaReservationOutcome quotaOutcome = usageQuotaService.reserve(
                    rule.userId(),
                    eventId,
                    deliveryId,
                    PlanFeatureKey.MONTHLY_DM.key(),
                    rule.igAccountId()
            );
            if (quotaOutcome != QuotaReservationOutcome.RESERVED
                    && quotaOutcome != QuotaReservationOutcome.ALREADY_RESERVED) {
                String skipReason = mapQuotaSkipReason(quotaOutcome);
                recordRuleActivity(eventId, rule, ActivityEventType.FAILED, "Blocked by plan quota: " + skipReason);
                return skipClaimedDelivery(eventId, deliveryId, skipReason);
            }
        }

        if (rule.followGateEnabled()) {
            FollowerCheckStatus followerStatus =
                    messagingClient.checkFollowerStatus(rule.commenterId(), accessToken);
            if (followerStatus != FollowerCheckStatus.FOLLOWING) {
                return sendFollowGateAndPostPublicReply(eventId, deliveryId, rule, accessToken);
            }
        }

        boolean allowDmCard = rule.dmCard() != null
                && isFeatureAllowed(rule.userId(), PlanFeatureKey.DM_CARDS);
        if (rule.dmCard() != null && !allowDmCard
                && (rule.replyMessage() == null || rule.replyMessage().isBlank())) {
            recordRuleActivity(eventId, rule, ActivityEventType.FAILED, "Blocked: DM cards not included in current plan");
            return skipClaimedDelivery(eventId, deliveryId, "DM_CARDS_NOT_INCLUDED");
        }

        PrivateReplyResponse response;
        try {
            if (story) {
                response = messagingClient.sendDirectMessage(rule.igAccountId(), rule.commenterId(),
                        rule.replyMessage(), allowDmCard ? rule.dmCard() : null, accessToken);
            } else {
                response = allowDmCard
                    ? messagingClient.sendPrivateReply(
                            rule.igAccountId(),
                            rule.commentId(),
                            rule.replyMessage(),
                            rule.dmCard(),
                            accessToken
                    )
                    : messagingClient.sendPrivateReply(
                            rule.igAccountId(),
                            rule.commentId(),
                            rule.replyMessage(),
                            accessToken
                    );
            }
        } catch (RuntimeException exception) {
            return handleSendingFailure(eventId, deliveryId, rule, exception);
        }


        try {
            statusService.markSent(deliveryId, response);
        } catch (RuntimeException exception) {
            recordRuleActivity(eventId, rule, ActivityEventType.FAILED, "STATUS_PERSISTENCE_FAILED");
            return new PrivateReplyExecutionResult(eventId, deliveryId, "UNKNOWN", "STATUS_PERSISTENCE_FAILED");
        }

        recordRuleActivity(eventId, rule, ActivityEventType.DM_SENT, "DM sent via Instagram");
        postPublicCommentReplyIfConfigured(rule, accessToken);

        return new PrivateReplyExecutionResult(eventId, deliveryId, "SENT", "META_MESSAGE_ACCEPTED");
    }

    private PrivateReplyExecutionResult sendFollowGateAndPostPublicReply(
            Long eventId,
            Long deliveryId,
            SelectedAutomationRule rule,
            String accessToken
    ) {
        String gateToken = followGateService.generateGateToken();
        boolean hasCustomButtonLabels = (rule.followGateFollowButtonTitle() != null && !rule.followGateFollowButtonTitle().isBlank())
                || (rule.followGateDoneButtonTitle() != null && !rule.followGateDoneButtonTitle().isBlank());
        DmCardPayload gateCard = hasCustomButtonLabels
                ? followGateService.buildFollowGateCard(
                        rule.instagramUsername(),
                        rule.followGateMessage(),
                        rule.followGateFollowButtonTitle(),
                        rule.followGateDoneButtonTitle(),
                        gateToken,
                        false
                )
                : followGateService.buildFollowGateCard(
                        rule.instagramUsername(),
                        rule.followGateMessage(),
                        gateToken,
                        false
                );

        PrivateReplyResponse gateResponse;
        try {
            gateResponse = StoryReply.isStory(rule.commentId())
                    ? messagingClient.sendDirectMessage(rule.igAccountId(), rule.commenterId(),
                            gateCard.title(), gateCard, accessToken)
                    : messagingClient.sendPrivateReply(
                    rule.igAccountId(),
                    rule.commentId(),
                    gateCard.title(),
                    gateCard,
                    accessToken
            );
        } catch (RuntimeException exception) {
            return handleSendingFailure(eventId, deliveryId, rule, exception);
        }

        try {
            followGateService.createPendingSession(eventId, deliveryId, rule, gateToken,
                    serializeDmCard(rule.dmCard()), gateResponse);
        } catch (RuntimeException ex) {
            log.error("Gate persistence failed deliveryId={} eventId={} type={}",
                    deliveryId, eventId, ex.getClass().getSimpleName());
            return handleSendingFailure(eventId, deliveryId, rule,
                    new IllegalStateException("META_DELIVERY_UNKNOWN"));
        }

        recordRuleActivity(eventId, rule, ActivityEventType.GATE_BLOCKED, "Follow gate prompt sent, awaiting follow");
        postPublicCommentReplyIfConfigured(rule, accessToken);

        return new PrivateReplyExecutionResult(eventId, deliveryId, "AWAITING_FOLLOW", "FOLLOW_GATE_SENT");
    }

    private void postPublicCommentReplyIfConfigured(SelectedAutomationRule rule, String accessToken) {
        if (StoryReply.isStory(rule.commentId())
                || !isFeatureAllowed(rule.userId(), PlanFeatureKey.PUBLIC_REPLIES)) {
            return;
        }
        if (rule.publicReplyMessage() != null && !rule.publicReplyMessage().isBlank()) {
            try {
                String replyResponse = messagingClient.postPublicCommentReply(
                        rule.commentId(),
                        rule.publicReplyMessage(),
                        accessToken
                );
                log.info("Public comment reply posted for commentId={} ruleId={} response={}",
                        rule.commentId(), rule.ruleId(), replyResponse);
            } catch (RuntimeException ex) {
                log.warn("Public comment reply failed after DM sent for commentId={} ruleId={}: {}",
                        rule.commentId(), rule.ruleId(), ex.getMessage());
            }
        }
    }

    private String fetchAccessToken(SelectedAutomationRule rule) {
        try {
            return accessTokenService.getAccessToken(
                    rule.userId(),
                    rule.instagramAccountId(),
                    rule.igAccountId()
            );
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private com.autodm.dto.PrivateReplyEligibilityResult checkFinalEligibility(
            SelectedAutomationRule rule,
            String accessToken
    ) {
        return finalEligibilityService.evaluate(
                rule.igAccountId(),
                rule.commentId(),
                rule.mediaId(),
                rule.commenterId(),
                accessToken
        );
    }

    private boolean hasRuleChanged(Long eventId, SelectedAutomationRule expectedRule) {
        var currentRule = selectionService.selectRule(eventId);
        return currentRule.isEmpty() || !expectedRule.equals(currentRule.get());
    }

    private boolean isFeatureAllowed(Long userId, PlanFeatureKey featureKey) {
        if (entitlementService == null || userId == null) {
            return true;
        }
        EntitlementResult<Boolean> result = entitlementService.hasFeature(userId, featureKey.key());
        return result.status() == EntitlementResult.Status.AVAILABLE
                && Boolean.TRUE.equals(result.value().orElse(false));
    }

    private static String mapQuotaSkipReason(QuotaReservationOutcome outcome) {
        return switch (outcome) {
            case NO_ACTIVE_SUBSCRIPTION -> "NO_ACTIVE_SUBSCRIPTION";
            case QUOTA_EXHAUSTED -> "MONTHLY_DM_QUOTA_EXHAUSTED";
            case MISSING_LIMIT, INVALID_LIMIT -> "PLAN_LIMIT_UNAVAILABLE";
            case ALREADY_COMMITTED -> "QUOTA_ALREADY_COMMITTED";
            case ALREADY_RELEASED -> "QUOTA_ALREADY_RELEASED";
            case IN_PROGRESS, UNKNOWN, CONFLICT, RESERVATION_NOT_FOUND -> "QUOTA_RESERVATION_REJECTED";
            case RESERVED, ALREADY_RESERVED -> "RESERVED";
            default -> "QUOTA_RESERVATION_REJECTED";
        };
    }

    private PrivateReplyExecutionResult result(Long eventId, String status, String reason) {
        return new PrivateReplyExecutionResult(eventId, null, status, reason);
    }

    private PrivateReplyExecutionResult skipClaimedDelivery(Long eventId, Long deliveryId, String reason) {
        try {
            statusService.markSkipped(deliveryId, reason);
        } catch (RuntimeException exception) {
            return new PrivateReplyExecutionResult(eventId, deliveryId, "UNKNOWN", "STATUS_PERSISTENCE_FAILED");
        }
        return new PrivateReplyExecutionResult(eventId, deliveryId, "SKIPPED", reason);
    }

    private PrivateReplyExecutionResult handleSendingFailure(
            Long eventId,
            Long deliveryId,
            SelectedAutomationRule rule,
            RuntimeException exception
    ) {
        String errorCode = resolveSendingErrorCode(exception);
        if ("META_HTTP_429".equals(errorCode)) {
            try {
                statusService.releaseRateLimited(deliveryId);
                return new PrivateReplyExecutionResult(eventId, null, "BLOCKED", "META_HTTP_429");
            } catch (RuntimeException releaseException) {
                log.warn("Failed to release rate-limited deliveryId={} for retry: {}",
                        deliveryId, releaseException.getMessage());
            }
        }

        boolean confirmedRejection = errorCode.equals("META_HTTP_400")
                || errorCode.equals("META_HTTP_401")
                || errorCode.equals("META_HTTP_403")
                || errorCode.equals("META_HTTP_404");

        try {
            if (confirmedRejection) {
                statusService.markFailed(deliveryId, errorCode);
            } else {
                statusService.markUnknown(deliveryId, errorCode);
            }
        } catch (RuntimeException persistenceException) {
            recordRuleActivity(eventId, rule, ActivityEventType.FAILED, "STATUS_PERSISTENCE_FAILED");
            return new PrivateReplyExecutionResult(eventId, deliveryId, "UNKNOWN", "STATUS_PERSISTENCE_FAILED");
        }

        recordRuleActivity(eventId, rule, ActivityEventType.FAILED, errorCode);
        return new PrivateReplyExecutionResult(
                eventId,
                deliveryId,
                confirmedRejection ? "FAILED" : "UNKNOWN",
                errorCode
        );
    }

    private void recordRuleActivity(
            Long eventId,
            SelectedAutomationRule rule,
            ActivityEventType eventType,
            String details
    ) {
        if (activityLogService == null || rule == null) {
            return;
        }
        activityLogService.recordInNewTransaction(
                rule.userId(),
                rule.instagramAccountId(),
                rule.igAccountId(),
                rule.instagramUsername(),
                rule.ruleId(),
                rule.ruleName(),
                eventId,
                rule.commentId(),
                rule.commenterUsername(),
                rule.commentText(),
                eventType,
                details
        );
    }

    private String serializeDmCard(DmCardPayload card) {
        if (card == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(card);
        } catch (JacksonException exception) {
            throw new IllegalStateException("DM_CARD_SERIALIZATION_FAILED", exception);
        }
    }

    private String resolveSendingErrorCode(RuntimeException exception) {
        String message = exception.getMessage();
        if (message == null) {
            return "META_DELIVERY_UNKNOWN";
        }
        if (message.matches("META_HTTP_[45][0-9]{2}")) {
            return message;
        }
        if ("META_INVALID_RESPONSE".equals(message)) {
            return "META_INVALID_RESPONSE";
        }
        return "META_DELIVERY_UNKNOWN";
    }
}
