package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.InstagramPostbackEvent;
import com.autodm.dto.PrivateReplyEligibilityResult;
import com.autodm.dto.PrivateReplyExecutionResult;
import com.autodm.dto.PrivateReplyRequest;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.dto.ResolvedCommentEvent;
import com.autodm.dto.SelectedAutomationRule;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.FollowGateSession;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.entity.MessageDelivery;
import com.autodm.entity.User;
import com.autodm.enums.ActivityEventType;
import com.autodm.enums.FollowGateStatus;
import com.autodm.enums.FollowerCheckStatus;
import com.autodm.repository.FollowGateSessionRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;
import com.autodm.repository.MonthlyDmUsageRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Day4EngineActivityLoggingTest {

    @Test
    void shouldLogCommentReceivedOnlyForNewlyInsertedWebhookEvents() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ActivityLogService activityLogService = mock(ActivityLogService.class);
        var eventService = new InstagramWebhookEventService(jdbcTemplate, activityLogService);

        when(jdbcTemplate.batchUpdate(anyString(), any(BatchPreparedStatementSetter.class)))
                .thenReturn(new int[]{1, 0});

        var fresh = new ResolvedCommentEvent(
                5L, 1L,
                new InstagramCommentEvent("ig-1", "c-new", "LINK", "u1", "fresh_fan", "m-1", 1700000000L)
        );
        var duplicate = new ResolvedCommentEvent(
                5L, 1L,
                new InstagramCommentEvent("ig-1", "c-dup", "LINK", "u2", "dup_fan", "m-1", 1700000001L)
        );

        eventService.storeEvents(List.of(fresh, duplicate));

        verify(activityLogService, times(1)).record(
                eq(1L), eq(5L), eq("ig-1"), isNull(), isNull(), isNull(), isNull(),
                eq("c-new"), eq("fresh_fan"), eq("LINK"),
                eq(ActivityEventType.COMMENT_RECEIVED), contains("m-1")
        );
    }

    @Test
    void shouldLogMatchedDmSentAndFailedInExecutionService() {
        var eligibility = mock(PrivateReplyEligibilityService.class);
        var selection = mock(AutomationRuleSelectionService.class);
        var messaging = mock(InstagramMessagingClient.class);
        var tokenService = mock(InstagramAccessTokenService.class);
        var finalEligibility = mock(FinalPrivateReplyEligibilityService.class);
        var reservation = mock(MessageDeliveryReservationService.class);
        var statusService = mock(MessageDeliveryStatusService.class);
        var activityLogService = mock(ActivityLogService.class);

        var service = new PrivateReplyExecutionService(
                eligibility, selection, messaging, tokenService, finalEligibility,
                reservation, statusService, JsonMapper.builder().build(),
                AccountReplyRateLimiter.unlimited(), null, activityLogService
        );

        var rule = new SelectedAutomationRule(
                9L, 100L, null, null, 1L, 5L, "ig-1", "c-1", "m-1", "u-1", "Here is link!",
                null, null, false, null, null, null, "creator_a", "Link Rule", "fan_raj", "LINK"
        );

        when(messaging.isMessagingEnabled()).thenReturn(true);
        when(eligibility.evaluateById(11L)).thenReturn(PrivateReplyEligibilityResult.allowed());
        when(selection.selectRule(11L)).thenReturn(Optional.of(rule));
        when(messaging.preparePrivateReply("c-1", "Here is link!"))
                .thenReturn(PrivateReplyRequest.of("c-1", "Here is link!"));
        when(tokenService.getAccessToken(1L, 5L, "ig-1")).thenReturn("tok");
        when(finalEligibility.evaluate("ig-1", "c-1", "m-1", "u-1", "tok"))
                .thenReturn(PrivateReplyEligibilityResult.allowed());
        when(reservation.reserveDelivery(11L, 9L, 100L, "ig-1", "c-1", "Here is link!"))
                .thenReturn(Optional.of(77L));
        when(reservation.claimDelivery(77L)).thenReturn(true);
        when(messaging.sendPrivateReply("ig-1", "c-1", "Here is link!", "tok"))
                .thenReturn(new PrivateReplyResponse("u-1", "mid.1"));

        PrivateReplyExecutionResult result = service.executePrivateReply(11L);
        assertEquals("SENT", result.status());

        verify(activityLogService).recordInNewTransaction(
                eq(1L), eq(5L), eq("ig-1"), eq("creator_a"), eq(9L), eq("Link Rule"),
                eq(11L), eq("c-1"), eq("fan_raj"), eq("LINK"),
                eq(ActivityEventType.MATCHED), contains("Link Rule")
        );
        verify(activityLogService).recordInNewTransaction(
                eq(1L), eq(5L), eq("ig-1"), eq("creator_a"), eq(9L), eq("Link Rule"),
                eq(11L), eq("c-1"), eq("fan_raj"), eq("LINK"),
                eq(ActivityEventType.DM_SENT), anyString()
        );
    }

    @Test
    void shouldLogGateBlockedAndUnlockedDmSentInFollowGateService() {
        var sessionRepo = mock(FollowGateSessionRepository.class);
        var messaging = mock(InstagramMessagingClient.class);
        var tokenService = mock(InstagramAccessTokenService.class);
        var statusService = mock(MessageDeliveryStatusService.class);
        var em = mock(EntityManager.class);
        var activityLogService = mock(ActivityLogService.class);

        var entitlements = mock(EntitlementService.class);
        when(entitlements.hasFeature(1L, "follow_gate")).thenReturn(EntitlementResult.available(true));
        var service = new FollowGateService(
                sessionRepo, messaging, tokenService, statusService, em,
                JsonMapper.builder().build(), activityLogService, entitlements
        );

        User user = User.builder().id(1L).build();
        InstagramAccount acc = InstagramAccount.builder().id(5L).igUserId("ig-1").username("creator_a").build();
        AutomationRule rule = AutomationRule.builder().id(9L).followGateEnabled(true).name("VIP Rule").build();
        InstagramWebhookEvent event = InstagramWebhookEvent.builder()
                .id(11L).commenterUsername("fan_priya").commentText("VIP").build();
        MessageDelivery delivery = MessageDelivery.builder().id(77L).build();

        FollowGateSession session = FollowGateSession.builder()
                .id(33L)
                .gateToken("tok123")
                .user(user)
                .instagramAccount(acc)
                .automationRule(rule)
                .webhookEvent(event)
                .messageDelivery(delivery)
                .igAccountId("ig-1")
                .igUsername("creator_a")
                .commentId("c-1")
                .commenterId("u-1")
                .recipientIgId("u-1")
                .targetReplyMessage("Unlocked!")
                .status(FollowGateStatus.PENDING_FOLLOW)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        when(sessionRepo.claimEvent("ig-1", "mid.check1")).thenReturn(1);
        when(sessionRepo.claimEvent("ig-1", "mid.check2")).thenReturn(1);
        when(sessionRepo.claimEvent("ig-1", "unlock:tok123")).thenReturn(1);
        when(sessionRepo.findByGateToken("tok123")).thenReturn(Optional.of(session));
        when(messaging.isMessagingEnabled()).thenReturn(true);
        when(tokenService.getAccessToken(1L, 5L, "ig-1")).thenReturn("tok");
        when(messaging.checkFollowerStatus("u-1", "tok"))
                .thenReturn(FollowerCheckStatus.NOT_FOLLOWING)
                .thenReturn(FollowerCheckStatus.FOLLOWING);
        when(messaging.sendDirectMessage(eq("ig-1"), eq("u-1"), anyString(), any(DmCardPayload.class), eq("tok")))
                .thenReturn(new PrivateReplyResponse("u-1", "mid.gate"));
        when(messaging.sendDirectMessage(eq("ig-1"), eq("u-1"), eq("Unlocked!"), isNull(), eq("tok")))
                .thenReturn(new PrivateReplyResponse("u-1", "mid.unlock"));

        String firstOutcome = service.handlePostbackEvent(
                new InstagramPostbackEvent("ig-1", "u-1", "ig-1", "FOLLOW_GATE:tok123", null, "mid.check1", null)
        );
        assertEquals("STILL_NOT_FOLLOWING", firstOutcome);
        verify(activityLogService).record(
                eq(1L), eq(5L), eq("ig-1"), eq("creator_a"), eq(9L), eq("VIP Rule"),
                eq(11L), eq("c-1"), eq("fan_priya"), eq("VIP"),
                eq(ActivityEventType.GATE_BLOCKED), anyString()
        );

        String secondOutcome = service.handlePostbackEvent(
                new InstagramPostbackEvent("ig-1", "u-1", "ig-1", "FOLLOW_GATE:tok123", null, "mid.check2", null)
        );
        assertEquals("UNLOCKED", secondOutcome);
        verify(activityLogService).record(
                eq(1L), eq(5L), eq("ig-1"), eq("creator_a"), eq(9L), eq("VIP Rule"),
                eq(11L), eq("c-1"), eq("fan_priya"), eq("VIP"),
                eq(ActivityEventType.DM_SENT), anyString()
        );
    }

    @Test
    void shouldIncrementMonthlyDmCounterWhenDeliveryMarkedSentOrUnlocked() {
        var deliveryRepo = mock(MessageDeliveryRepository.class);
        var usageRepo = mock(MonthlyDmUsageRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);

        var usageService = new MonthlyDmUsageService(usageRepo, accountRepo, fixedClock);
        var statusService = new MessageDeliveryStatusService(deliveryRepo, usageService);

        when(deliveryRepo.markDeliverySent(10L, "mid.1", "rec.1")).thenReturn(1);
        when(deliveryRepo.markAwaitingFollowSent(20L, "mid.2", "rec.2")).thenReturn(1);

        statusService.markSent(10L, new PrivateReplyResponse("rec.1", "mid.1"));
        statusService.markUnlockedSent(20L, new PrivateReplyResponse("rec.2", "mid.2"));

        verify(usageRepo).incrementForDelivery(10L, "2026-12");
        verify(usageRepo).incrementForDelivery(20L, "2026-12");
    }

    @Test
    void shouldLogWorkerFailureWhenRetriesExhausted() {
        var claimService = mock(WebhookEventClaimService.class);
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var executionService = mock(PrivateReplyExecutionService.class);
        var activityLogService = mock(ActivityLogService.class);

        var worker = new InstagramWebhookWorker(
                claimService, eventRepo, executionService, activityLogService,
                10, 1, 120, 1, false, 5, 15, 300
        );
        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "messagingEnabled", true);

        when(claimService.claimPendingBatch(eq(10), eq(120), anyString())).thenReturn(List.of(99L));
        when(executionService.executePrivateReply(99L))
                .thenReturn(new PrivateReplyExecutionResult(99L, null, "BLOCKED", "COMMENT_HTTP_404"));

        worker.processPendingEvents();

        verify(eventRepo).completeEvent(99L, "FAILED");
        verify(activityLogService).recordForWebhookEvent(99L, ActivityEventType.FAILED, "COMMENT_HTTP_404");
    }
}
