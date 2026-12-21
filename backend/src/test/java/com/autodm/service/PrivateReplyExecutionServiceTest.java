package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.PrivateReplyEligibilityResult;
import com.autodm.dto.PrivateReplyRequest;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.dto.SelectedAutomationRule;
import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
import com.autodm.enums.FollowerCheckStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PrivateReplyExecutionServiceTest {

    private static final Long EVENT_ID = 1L;
    private static final Long REPLY_VARIANT_ID = 100L;
    private static final Long DELIVERY_ID = 10L;
    private static final String IG_ACCOUNT_ID = "17841400000000001";
    private static final String COMMENT_ID = "17900000000000001";
    private static final String MEDIA_ID = "18000000000000001";
    private static final String COMMENTER_ID = "123456789";
    private static final String REPLY_MESSAGE = "Thanks for your interest!";
    private static final String ACCESS_TOKEN = "dummy-test-token";
    private static final PrivateReplyResponse RESPONSE =
            new PrivateReplyResponse(COMMENTER_ID, "mid.test123");

    private PrivateReplyEligibilityService eligibilityService;
    private AutomationRuleSelectionService selectionService;
    private InstagramMessagingClient messagingClient;
    private InstagramAccessTokenService accessTokenService;
    private FinalPrivateReplyEligibilityService finalEligibilityService;
    private MessageDeliveryReservationService reservationService;
    private MessageDeliveryStatusService statusService;
    private PrivateReplyExecutionService service;
    private SelectedAutomationRule selectedRule;

    @BeforeEach
    void setUp() {
        eligibilityService = mock(PrivateReplyEligibilityService.class);
        selectionService = mock(AutomationRuleSelectionService.class);
        messagingClient = mock(InstagramMessagingClient.class);
        accessTokenService = mock(InstagramAccessTokenService.class);
        finalEligibilityService = mock(FinalPrivateReplyEligibilityService.class);
        reservationService = mock(MessageDeliveryReservationService.class);
        statusService = mock(MessageDeliveryStatusService.class);

        service = new PrivateReplyExecutionService(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService
        );

        selectedRule = new SelectedAutomationRule(
                1L, REPLY_VARIANT_ID, 1L, 5L, IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, REPLY_MESSAGE
        );
    }

    private void prepareValidRule() {
        when(eligibilityService.evaluateById(EVENT_ID))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID))
                .thenReturn(Optional.of(selectedRule));
        when(messagingClient.preparePrivateReply(COMMENT_ID, REPLY_MESSAGE))
                .thenReturn(PrivateReplyRequest.of(COMMENT_ID, REPLY_MESSAGE));
    }

    private void prepareVerifiedRule() {
        prepareValidRule();
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID))
                .thenReturn(ACCESS_TOKEN);
        when(finalEligibilityService.evaluate(
                IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
    }

    private void prepareEnabledExecution() {
        prepareVerifiedRule();
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
    }

    private void stubReservation(Optional<Long> reservation) {
        when(reservationService.reserveDelivery(
                EVENT_ID, 1L, REPLY_VARIANT_ID, IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE))
                .thenReturn(reservation);
    }

    private void prepareClaimedExecution() {
        prepareEnabledExecution();
        stubReservation(Optional.of(DELIVERY_ID));
        when(reservationService.claimDelivery(DELIVERY_ID)).thenReturn(true);
    }

    private void stubSuccessfulSend() {
        when(messagingClient.sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN))
                .thenReturn(RESPONSE);
    }

    private void verifyNoMessageSent() {
        verify(messagingClient, never()).sendPrivateReply(
                nullable(String.class), nullable(String.class),
                nullable(String.class), nullable(String.class));
    }

    private void assertNoDeliverySideEffects() {
        verifyNoInteractions(reservationService, statusService);
        verifyNoMessageSent();
    }

    private void assertSendingFailure(String exceptionMessage, String status, String code) {
        prepareClaimedExecution();
        when(messagingClient.sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN))
                .thenThrow(new IllegalStateException(exceptionMessage));
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals(EVENT_ID, result.eventId());
        assertEquals(DELIVERY_ID, result.deliveryId());
        assertEquals(status, result.status());
        assertEquals(code, result.reason());
        if ("FAILED".equals(status)) {
            verify(statusService).markFailed(DELIVERY_ID, code);
        } else {
            verify(statusService).markUnknown(DELIVERY_ID, code);
        }
        verifyNoMoreInteractions(statusService);
        verify(messagingClient, times(1)).sendPrivateReply(
                nullable(String.class), nullable(String.class),
                nullable(String.class), nullable(String.class));
    }

    private void assertClaimedSkip(String reason) {
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals(DELIVERY_ID, result.deliveryId());
        assertEquals("SKIPPED", result.status());
        assertEquals(reason, result.reason());
        verify(statusService).markSkipped(DELIVERY_ID, reason);
        verifyNoMoreInteractions(statusService);
        verifyNoMessageSent();
    }

    @Test
    void shouldRejectNullEventId() {
        var result = service.executePrivateReply(null);
        assertEquals("SKIPPED", result.status());
        assertEquals("INVALID_EVENT_ID", result.reason());
        assertNull(result.deliveryId());
        verifyNoInteractions(eligibilityService, selectionService,
                messagingClient, accessTokenService, finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldRejectZeroEventId() {
        var result = service.executePrivateReply(0L);
        assertEquals("SKIPPED", result.status());
        assertEquals("INVALID_EVENT_ID", result.reason());
        verifyNoInteractions(eligibilityService, selectionService,
                messagingClient, accessTokenService, finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldRejectNegativeEventId() {
        var result = service.executePrivateReply(-1L);
        assertEquals("SKIPPED", result.status());
        assertEquals("INVALID_EVENT_ID", result.reason());
        verifyNoInteractions(eligibilityService, selectionService,
                messagingClient, accessTokenService, finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldBlockExecutionWhenMessagingDisabled() {
        when(messagingClient.isMessagingEnabled()).thenReturn(false);
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("BLOCKED", result.status());
        assertEquals("MESSAGING_DISABLED", result.reason());
        verifyNoInteractions(eligibilityService, selectionService,
                accessTokenService, finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldRejectIneligibleExecution() {
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID))
                .thenReturn(PrivateReplyEligibilityResult.rejected("DELIVERY_ALREADY_EXISTS"));
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("SKIPPED", result.status());
        assertEquals("DELIVERY_ALREADY_EXISTS", result.reason());
        verifyNoInteractions(selectionService, accessTokenService, finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldSkipExecutionWithoutMatchingRule() {
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID)).thenReturn(Optional.empty());
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("SKIPPED", result.status());
        assertEquals("NO_MATCHING_RULE", result.reason());
        verifyNoInteractions(accessTokenService, finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldRejectInvalidPrivateReplyRequest() {
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID)).thenReturn(Optional.of(selectedRule));
        when(messagingClient.preparePrivateReply(COMMENT_ID, REPLY_MESSAGE))
                .thenThrow(new IllegalArgumentException("Invalid private reply"));

        assertThrows(IllegalArgumentException.class, () -> service.executePrivateReply(EVENT_ID));
        verifyNoInteractions(accessTokenService, finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldBlockExecutionWhenTokenRetrievalFails() {
        prepareEnabledExecution();
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID))
                .thenThrow(new IllegalStateException("dummy failure"));
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("BLOCKED", result.status());
        assertEquals("ACCESS_TOKEN_RETRIEVAL_FAILED", result.reason());
        verifyNoInteractions(finalEligibilityService);
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldBlockExecutionWhenFinalEligibilityFails() {
        prepareEnabledExecution();
        when(finalEligibilityService.evaluate(
                IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(PrivateReplyEligibilityResult.rejected("COMMENT_MEDIA_MISMATCH"));
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("BLOCKED", result.status());
        assertEquals("COMMENT_MEDIA_MISMATCH", result.reason());
        assertNoDeliverySideEffects();
    }

    @Test
    void shouldSkipExecutionWhenReservationRejected() {
        prepareEnabledExecution();
        stubReservation(Optional.empty());
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("SKIPPED", result.status());
        assertEquals("DELIVERY_NOT_RESERVED", result.reason());
        assertNull(result.deliveryId());
        verify(reservationService, never()).claimDelivery(anyLong());
        verifyNoInteractions(statusService);
        verifyNoMessageSent();
    }

    @Test
    void shouldBlockExecutionWhenClaimRejected() {
        prepareEnabledExecution();
        stubReservation(Optional.of(DELIVERY_ID));
        when(reservationService.claimDelivery(DELIVERY_ID)).thenReturn(false);
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("BLOCKED", result.status());
        assertEquals("DELIVERY_CLAIM_REJECTED", result.reason());
        assertEquals(DELIVERY_ID, result.deliveryId());
        verifyNoInteractions(statusService);
        verifyNoMessageSent();
    }

    @Test
    void shouldReserveClaimAndSendInCorrectOrder() {
        prepareClaimedExecution();
        stubSuccessfulSend();
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals(EVENT_ID, result.eventId());
        assertEquals(DELIVERY_ID, result.deliveryId());
        assertEquals("SENT", result.status());
        assertEquals("META_MESSAGE_ACCEPTED", result.reason());
        var order = inOrder(messagingClient, eligibilityService, selectionService,
                accessTokenService, finalEligibilityService, reservationService, statusService);
        order.verify(messagingClient).isMessagingEnabled();
        order.verify(eligibilityService).evaluateById(EVENT_ID);
        order.verify(selectionService).selectRule(EVENT_ID);
        order.verify(messagingClient).preparePrivateReply(COMMENT_ID, REPLY_MESSAGE);
        order.verify(accessTokenService).getAccessToken(1L, 5L, IG_ACCOUNT_ID);
        order.verify(finalEligibilityService).evaluate(
                IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN);
        order.verify(reservationService).reserveDelivery(
                EVENT_ID, 1L, REPLY_VARIANT_ID, IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE);
        order.verify(reservationService).claimDelivery(DELIVERY_ID);
        order.verify(selectionService).selectRule(EVENT_ID);
        order.verify(messagingClient).isMessagingEnabled();
        order.verify(messagingClient).sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN);
        order.verify(statusService).markSent(DELIVERY_ID, RESPONSE);
        verifyNoMoreInteractions(statusService);
        verify(accessTokenService, times(1)).getAccessToken(1L, 5L, IG_ACCOUNT_ID);
        verify(finalEligibilityService, times(1)).evaluate(
                IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN);
        verify(messagingClient, times(1)).sendPrivateReply(
                nullable(String.class), nullable(String.class),
                nullable(String.class), nullable(String.class));
    }

    @Test
    void shouldHandleBadRequest() {
        assertSendingFailure("META_HTTP_400", "FAILED", "META_HTTP_400");
    }

    @Test
    void shouldHandleUnauthorized() {
        assertSendingFailure("META_HTTP_401", "FAILED", "META_HTTP_401");
    }

    @Test
    void shouldHandleForbidden() {
        assertSendingFailure("META_HTTP_403", "FAILED", "META_HTTP_403");
    }

    @Test
    void shouldHandleNotFound() {
        assertSendingFailure("META_HTTP_404", "FAILED", "META_HTTP_404");
    }

    @Test
    void shouldHandleRateLimited() {
        prepareClaimedExecution();
        when(messagingClient.sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN))
                .thenThrow(new IllegalStateException("META_HTTP_429"));

        var result = service.executePrivateReply(EVENT_ID);

        assertEquals(EVENT_ID, result.eventId());
        assertNull(result.deliveryId());
        assertEquals("BLOCKED", result.status());
        assertEquals("META_HTTP_429", result.reason());
        verify(statusService).releaseRateLimited(DELIVERY_ID);
        verifyNoMoreInteractions(statusService);
    }

    @Test
    void shouldFallbackToUnknownWhenRateLimitedDeliveryReleaseFails() {
        prepareClaimedExecution();
        when(messagingClient.sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN))
                .thenThrow(new IllegalStateException("META_HTTP_429"));
        doThrow(new IllegalStateException("DELIVERY_STATUS_TRANSITION_REJECTED"))
                .when(statusService).releaseRateLimited(DELIVERY_ID);

        var result = service.executePrivateReply(EVENT_ID);

        assertEquals(EVENT_ID, result.eventId());
        assertEquals(DELIVERY_ID, result.deliveryId());
        assertEquals("UNKNOWN", result.status());
        assertEquals("META_HTTP_429", result.reason());
        verify(statusService).releaseRateLimited(DELIVERY_ID);
        verify(statusService).markUnknown(DELIVERY_ID, "META_HTTP_429");
    }

    @Test
    void shouldHandleServerError() {
        assertSendingFailure("META_HTTP_500", "UNKNOWN", "META_HTTP_500");
    }

    @Test
    void shouldHandleTimeout() {
        assertSendingFailure("META_DELIVERY_UNKNOWN", "UNKNOWN", "META_DELIVERY_UNKNOWN");
    }

    @Test
    void shouldHandleInvalidResponse() {
        assertSendingFailure("META_INVALID_RESPONSE", "UNKNOWN", "META_INVALID_RESPONSE");
    }

    @Test
    void shouldHandleSensitiveException() {
        assertSendingFailure("dummy-test-token must not leak", "UNKNOWN", "META_DELIVERY_UNKNOWN");
    }

    @Test
    void shouldSkipWhenRuleChangesAfterClaim() {
        prepareClaimedExecution();
        var changed = new SelectedAutomationRule(1L, 101L, 1L, 5L,
                IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, "Changed reply");
        when(selectionService.selectRule(EVENT_ID)).thenReturn(
                Optional.of(selectedRule), Optional.of(changed));
        assertClaimedSkip("AUTOMATION_RULE_CHANGED");
    }

    @Test
    void shouldSkipWhenRuleDisappearsAfterClaim() {
        prepareClaimedExecution();
        when(selectionService.selectRule(EVENT_ID)).thenReturn(
                Optional.of(selectedRule), Optional.empty());
        assertClaimedSkip("AUTOMATION_RULE_CHANGED");
    }

    @Test
    void shouldSkipWhenMessagingDisabledAfterClaim() {
        prepareClaimedExecution();
        when(messagingClient.isMessagingEnabled()).thenReturn(true, false);
        assertClaimedSkip("MESSAGING_DISABLED");
    }

    @Test
    void shouldNotResendWhenSentPersistenceFails() {
        prepareClaimedExecution();
        stubSuccessfulSend();
        doThrow(new IllegalStateException("database failure"))
                .when(statusService).markSent(DELIVERY_ID, RESPONSE);
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals(DELIVERY_ID, result.deliveryId());
        assertEquals("UNKNOWN", result.status());
        assertEquals("STATUS_PERSISTENCE_FAILED", result.reason());
        verify(statusService).markSent(DELIVERY_ID, RESPONSE);
        verifyNoMoreInteractions(statusService);
        verify(messagingClient, times(1)).sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN);
    }

    @Test
    void shouldReturnUnknownWhenFailurePersistenceFails() {
        prepareClaimedExecution();
        when(messagingClient.sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN))
                .thenThrow(new IllegalStateException("META_HTTP_400"));
        doThrow(new IllegalStateException("database failure"))
                .when(statusService).markFailed(DELIVERY_ID, "META_HTTP_400");
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("UNKNOWN", result.status());
        assertEquals("STATUS_PERSISTENCE_FAILED", result.reason());
        verify(statusService).markFailed(DELIVERY_ID, "META_HTTP_400");
        verifyNoMoreInteractions(statusService);
        verify(messagingClient, times(1)).sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN);
    }

    @Test
    void shouldNotSendWhenSkipPersistenceFails() {
        prepareClaimedExecution();
        when(messagingClient.isMessagingEnabled()).thenReturn(true, false);
        doThrow(new IllegalStateException("database failure"))
                .when(statusService).markSkipped(DELIVERY_ID, "MESSAGING_DISABLED");
        var result = service.executePrivateReply(EVENT_ID);
        assertEquals("UNKNOWN", result.status());
        assertEquals("STATUS_PERSISTENCE_FAILED", result.reason());
        verify(statusService).markSkipped(DELIVERY_ID, "MESSAGING_DISABLED");
        verifyNoMoreInteractions(statusService);
        verifyNoMessageSent();
    }

    @Test
    void shouldReserveClaimAndSendDmCardInCorrectOrder() {
        DmCardPayload card = new DmCardPayload(
                DmCardTemplateType.GENERIC,
                "Creator Guide",
                "Free PDF",
                "https://cdn.example.com/guide.png",
                "https://example.com/guide",
                List.of(new DmCardPayload.Button(
                        DmCardButtonType.WEB_URL,
                        "Download",
                        "https://example.com/guide",
                        null
                ))
        );
        SelectedAutomationRule cardRule = new SelectedAutomationRule(
                1L, null, 50L, card, 1L, 5L, IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, "Creator Guide"
        );

        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID)).thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID)).thenReturn(Optional.of(cardRule));
        when(messagingClient.preparePrivateReply(COMMENT_ID, "Creator Guide", card))
                .thenReturn(PrivateReplyRequest.ofCard(COMMENT_ID, card));
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(finalEligibilityService.evaluate(IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        when(reservationService.reserveDelivery(
                eq(EVENT_ID),
                eq(1L),
                isNull(),
                eq(50L),
                eq(IG_ACCOUNT_ID),
                eq(COMMENT_ID),
                eq("Creator Guide"),
                argThat(json -> json != null && json.contains("\"Creator Guide\"") && json.contains("\"https://example.com/guide\""))
        )).thenReturn(Optional.of(DELIVERY_ID));
        when(reservationService.claimDelivery(DELIVERY_ID)).thenReturn(true);
        when(messagingClient.sendPrivateReply(IG_ACCOUNT_ID, COMMENT_ID, "Creator Guide", card, ACCESS_TOKEN))
                .thenReturn(RESPONSE);

        var result = service.executePrivateReply(EVENT_ID);

        assertEquals("SENT", result.status());
        assertEquals(DELIVERY_ID, result.deliveryId());
        verify(messagingClient).sendPrivateReply(IG_ACCOUNT_ID, COMMENT_ID, "Creator Guide", card, ACCESS_TOKEN);
        verify(statusService).markSent(DELIVERY_ID, RESPONSE);
    }

    @Test
    void shouldBlockBeforeReservingWhenAccountRateLimitExceeded() {
        var rateLimiter = mock(AccountReplyRateLimiter.class);
        var limitedService = new PrivateReplyExecutionService(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                tools.jackson.databind.json.JsonMapper.builder().build(),
                rateLimiter
        );

        prepareEnabledExecution();
        when(rateLimiter.checkAndConsume(IG_ACCOUNT_ID)).thenReturn(30L);

        var result = limitedService.executePrivateReply(EVENT_ID);

        assertEquals("BLOCKED", result.status());
        assertEquals("ACCOUNT_RATE_LIMITED", result.reason());
        assertNull(result.deliveryId());
        verifyNoInteractions(reservationService, statusService);
        verifyNoMessageSent();
    }

    @Test
    void shouldPostPublicCommentReplyAfterDmSentAndKeepSentIfPublicReplyFails() {
        SelectedAutomationRule ruleWithPublicReply = new SelectedAutomationRule(
                1L, REPLY_VARIANT_ID, null, null, 1L, 5L, IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID,
                REPLY_MESSAGE, 88L, "Sent you a DM!"
        );

        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID)).thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID)).thenReturn(Optional.of(ruleWithPublicReply));
        when(messagingClient.preparePrivateReply(COMMENT_ID, REPLY_MESSAGE))
                .thenReturn(PrivateReplyRequest.of(COMMENT_ID, REPLY_MESSAGE));
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(finalEligibilityService.evaluate(IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        stubReservation(Optional.of(DELIVERY_ID));
        when(reservationService.claimDelivery(DELIVERY_ID)).thenReturn(true);
        stubSuccessfulSend();
        doThrow(new IllegalStateException("COMMENT_REPLY_HTTP_500"))
                .when(messagingClient).postPublicCommentReply(COMMENT_ID, "Sent you a DM!", ACCESS_TOKEN);

        var result = service.executePrivateReply(EVENT_ID);

        assertEquals("SENT", result.status());
        verify(statusService).markSent(DELIVERY_ID, RESPONSE);
        verify(messagingClient).postPublicCommentReply(COMMENT_ID, "Sent you a DM!", ACCESS_TOKEN);
    }

    @Test
    void shouldSendFollowGateCardWhenFollowGateEnabledAndCommenterNotFollowing() {
        executeGatePrompt(false);
    }

    @Test
    void failedGatePersistenceDoesNotAnnounceSuccessOrResend() {
        executeGatePrompt(true);
    }

    private void executeGatePrompt(boolean failPersistence) {
        FollowGateService followGateService = mock(FollowGateService.class);
        PrivateReplyExecutionService gatedService = new PrivateReplyExecutionService(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                tools.jackson.databind.json.JsonMapper.builder().build(),
                AccountReplyRateLimiter.unlimited(),
                followGateService
        );

        SelectedAutomationRule gatedRule = new SelectedAutomationRule(
                1L, REPLY_VARIANT_ID, null, null, 1L, 5L, IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID,
                REPLY_MESSAGE, 88L, "Check your DM!", true, null, "abhay"
        );
        DmCardPayload gateCard = new DmCardPayload(
                DmCardTemplateType.BUTTON,
                "Follow first to unlock 👇",
                null,
                null,
                null,
                List.of(
                        new DmCardPayload.Button(DmCardButtonType.WEB_URL, "Follow", "https://www.instagram.com/abhay/", null),
                        new DmCardPayload.Button(DmCardButtonType.POSTBACK, "I Followed", null, "FOLLOW_GATE:tok123")
                )
        );

        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID)).thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID)).thenReturn(Optional.of(gatedRule));
        when(messagingClient.preparePrivateReply(COMMENT_ID, REPLY_MESSAGE))
                .thenReturn(PrivateReplyRequest.of(COMMENT_ID, REPLY_MESSAGE));
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(finalEligibilityService.evaluate(IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        stubReservation(Optional.of(DELIVERY_ID));
        when(reservationService.claimDelivery(DELIVERY_ID)).thenReturn(true);
        when(messagingClient.checkFollowerStatus(COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(FollowerCheckStatus.NOT_FOLLOWING);
        when(followGateService.generateGateToken()).thenReturn("tok123");
        when(followGateService.buildFollowGateCard("abhay", null, "tok123", false))
                .thenReturn(gateCard);
        when(messagingClient.sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, gateCard.title(), gateCard, ACCESS_TOKEN))
                .thenReturn(RESPONSE);

        if (failPersistence) {
            when(followGateService.createPendingSession(EVENT_ID, DELIVERY_ID, gatedRule, "tok123", null, RESPONSE))
                    .thenThrow(new IllegalStateException("database unavailable"));
            assertEquals("UNKNOWN", gatedService.executePrivateReply(EVENT_ID).status());
            verify(statusService).markUnknown(DELIVERY_ID, "META_DELIVERY_UNKNOWN");
            verify(messagingClient, never()).postPublicCommentReply(anyString(), anyString(), anyString());
            verify(messagingClient, times(1)).sendPrivateReply(
                    IG_ACCOUNT_ID, COMMENT_ID, gateCard.title(), gateCard, ACCESS_TOKEN);
            return;
        }
        var result = gatedService.executePrivateReply(EVENT_ID);

        assertEquals("AWAITING_FOLLOW", result.status());
        assertEquals("FOLLOW_GATE_SENT", result.reason());
        verify(statusService, never()).markSent(DELIVERY_ID, RESPONSE);
        verify(followGateService).createPendingSession(
                EVENT_ID, DELIVERY_ID, gatedRule, "tok123", null, RESPONSE);
        verify(messagingClient).postPublicCommentReply(COMMENT_ID, "Check your DM!", ACCESS_TOKEN);
        verify(messagingClient, never()).sendPrivateReply(
                IG_ACCOUNT_ID, COMMENT_ID, REPLY_MESSAGE, ACCESS_TOKEN);
    }

    @Test
    void shouldBypassFollowGateWhenCommenterAlreadyFollows() {
        FollowGateService followGateService = mock(FollowGateService.class);
        PrivateReplyExecutionService gatedService = new PrivateReplyExecutionService(
                eligibilityService,
                selectionService,
                messagingClient,
                accessTokenService,
                finalEligibilityService,
                reservationService,
                statusService,
                tools.jackson.databind.json.JsonMapper.builder().build(),
                AccountReplyRateLimiter.unlimited(),
                followGateService
        );

        SelectedAutomationRule gatedRule = new SelectedAutomationRule(
                1L, REPLY_VARIANT_ID, null, null, 1L, 5L, IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID,
                REPLY_MESSAGE, null, null, true, null, "abhay"
        );

        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID)).thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID)).thenReturn(Optional.of(gatedRule));
        when(messagingClient.preparePrivateReply(COMMENT_ID, REPLY_MESSAGE))
                .thenReturn(PrivateReplyRequest.of(COMMENT_ID, REPLY_MESSAGE));
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(finalEligibilityService.evaluate(IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        stubReservation(Optional.of(DELIVERY_ID));
        when(reservationService.claimDelivery(DELIVERY_ID)).thenReturn(true);
        when(messagingClient.checkFollowerStatus(COMMENTER_ID, ACCESS_TOKEN))
                .thenReturn(FollowerCheckStatus.FOLLOWING);
        stubSuccessfulSend();

        var result = gatedService.executePrivateReply(EVENT_ID);

        assertEquals("SENT", result.status());
        verify(statusService).markSent(DELIVERY_ID, RESPONSE);
        verifyNoInteractions(followGateService);
    }

    @Test
    void storyReplyUsesSenderDirectlyWithoutCommentLookupOrPublicReply() {
        String key = StoryReply.key("mid.reply");
        selectedRule = new SelectedAutomationRule(
                1L, REPLY_VARIANT_ID, 1L, 5L, IG_ACCOUNT_ID, key, MEDIA_ID, COMMENTER_ID, REPLY_MESSAGE);
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(EVENT_ID)).thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selectionService.selectRule(EVENT_ID)).thenReturn(Optional.of(selectedRule));
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(reservationService.reserveDelivery(EVENT_ID, 1L, REPLY_VARIANT_ID, IG_ACCOUNT_ID, key, REPLY_MESSAGE))
                .thenReturn(Optional.of(DELIVERY_ID));
        when(reservationService.claimDelivery(DELIVERY_ID)).thenReturn(true);
        when(messagingClient.sendDirectMessage(IG_ACCOUNT_ID, COMMENTER_ID, REPLY_MESSAGE, null, ACCESS_TOKEN))
                .thenReturn(RESPONSE);
        assertEquals("SENT", service.executePrivateReply(EVENT_ID).status());
        verify(statusService).markSent(DELIVERY_ID, RESPONSE);
        verifyNoInteractions(finalEligibilityService);
        verifyNoMessageSent();
    }
}
