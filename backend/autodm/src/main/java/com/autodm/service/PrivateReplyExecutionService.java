package com.autodm.service;

import com.autodm.dto.PrivateReplyExecutionResult;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.dto.SelectedAutomationRule;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;


@Service
@RequiredArgsConstructor
public class PrivateReplyExecutionService {

    private final PrivateReplyEligibilityService eligibilityService;
    private final AutomationRuleSelectionService selectionService;
    private final InstagramMessagingClient messagingClient;
    private final InstagramAccessTokenService accessTokenService;
    private final FinalPrivateReplyEligibilityService finalEligibilityService;
    private final MessageDeliveryReservationService reservationService;
    private final MessageDeliveryStatusService statusService;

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
        messagingClient.preparePrivateReply(rule.commentId(), rule.replyMessage());

        String accessToken = fetchAccessToken(rule);
        if (accessToken == null) {
            return result(eventId, "BLOCKED", "ACCESS_TOKEN_RETRIEVAL_FAILED");
        }

        var finalEligibility = checkFinalEligibility(rule, accessToken);
        if (!finalEligibility.eligible()) {
            return result(eventId, "BLOCKED", finalEligibility.reason());
        }


        var reservedDelivery = reservationService.reserveDelivery(
                eventId,
                rule.ruleId(),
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


        PrivateReplyResponse response;
        try {
            response = messagingClient.sendPrivateReply(
                    rule.igAccountId(),
                    rule.commentId(),
                    rule.replyMessage(),
                    accessToken
            );
        } catch (RuntimeException exception) {
            return handleSendingFailure(eventId, deliveryId, exception);
        }


        try {
            statusService.markSent(deliveryId, response);
        } catch (RuntimeException exception) {
            return new PrivateReplyExecutionResult(eventId, deliveryId, "UNKNOWN", "STATUS_PERSISTENCE_FAILED");
        }

        return new PrivateReplyExecutionResult(eventId, deliveryId, "SENT", "META_MESSAGE_ACCEPTED");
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
            RuntimeException exception
    ) {
        String errorCode = resolveSendingErrorCode(exception);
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
            return new PrivateReplyExecutionResult(eventId, deliveryId, "UNKNOWN", "STATUS_PERSISTENCE_FAILED");
        }

        return new PrivateReplyExecutionResult(
                eventId,
                deliveryId,
                confirmedRejection ? "FAILED" : "UNKNOWN",
                errorCode
        );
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
