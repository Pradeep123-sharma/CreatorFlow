package com.autodm.service;

import com.autodm.dto.PrivateReplyExecutionResult;
import com.autodm.repository.InstagramWebhookEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class InstagramWebhookWorkerTest {

    @Test
    void shouldDoNothingWhenWorkerMessagingOrRoleDisabled() {
        var claimService = mock(WebhookEventClaimService.class);
        var eventRepository = mock(InstagramWebhookEventRepository.class);
        var executionService = mock(PrivateReplyExecutionService.class);
        var worker = new InstagramWebhookWorker(
                claimService, eventRepository, executionService, 20, 1, 120, 1);

        ReflectionTestUtils.setField(worker, "workerEnabled", false);
        ReflectionTestUtils.setField(worker, "messagingEnabled", true);
        worker.processPendingEvents();
        verifyNoInteractions(claimService, eventRepository, executionService);

        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "messagingEnabled", false);
        worker.processPendingEvents();
        verifyNoInteractions(claimService, eventRepository, executionService);

        ReflectionTestUtils.setField(worker, "messagingEnabled", true);
        ReflectionTestUtils.setField(worker, "appRole", "web");
        worker.processPendingEvents();
        verifyNoInteractions(claimService, eventRepository, executionService);
    }

    @Test
    void shouldTransitionAndRetryOnlySafeTransientPreSendFailures() {
        var claimService = mock(WebhookEventClaimService.class);
        var eventRepository = mock(InstagramWebhookEventRepository.class);
        var executionService = mock(PrivateReplyExecutionService.class);
        var worker = new InstagramWebhookWorker(
                claimService, eventRepository, executionService, 10, 1, 120, 1);

        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "messagingEnabled", true);

        when(claimService.claimPendingBatch(eq(10), eq(120), anyString()))
                .thenReturn(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L));
        when(executionService.executePrivateReply(1L))
                .thenReturn(new PrivateReplyExecutionResult(1L, 10L, "SENT", "META_MESSAGE_ACCEPTED"));
        when(executionService.executePrivateReply(2L))
                .thenReturn(new PrivateReplyExecutionResult(2L, null, "SKIPPED", "NO_MATCHING_RULE"));
        when(executionService.executePrivateReply(3L))
                .thenReturn(new PrivateReplyExecutionResult(3L, 30L, "UNKNOWN", "META_DELIVERY_UNKNOWN"));
        when(executionService.executePrivateReply(4L))
                .thenReturn(new PrivateReplyExecutionResult(4L, null, "BLOCKED", "COMMENT_HTTP_429"));
        when(executionService.executePrivateReply(5L))
                .thenReturn(new PrivateReplyExecutionResult(5L, null, "BLOCKED", "COMMENT_HTTP_404"));
        when(executionService.executePrivateReply(6L))
                .thenThrow(new RuntimeException("Transient DB error"));
        when(executionService.executePrivateReply(7L))
                .thenReturn(new PrivateReplyExecutionResult(7L, 70L, "AWAITING_FOLLOW", "FOLLOW_GATE_SENT"));

        when(eventRepository.findRetryCountById(4L)).thenReturn(0);
        when(eventRepository.findRetryCountById(6L)).thenReturn(5);
        when(eventRepository.scheduleRetry(eq(4L), anyInt(), eq("COMMENT_HTTP_429"), eq(5))).thenReturn(1);
        when(eventRepository.scheduleRetry(eq(6L), anyInt(), eq("WORKER_EXECUTION_ERROR"), eq(5))).thenReturn(0);

        worker.processPendingEvents();

        verify(eventRepository).completeEvent(1L, "PROCESSED");
        verify(eventRepository).completeEvent(2L, "SKIPPED");
        verify(eventRepository).completeEvent(7L, "PROCESSED");

        verify(eventRepository).completeEvent(3L, "FAILED");
        verify(eventRepository, never()).scheduleRetry(eq(3L), anyInt(), anyString(), anyInt());

        verify(eventRepository).scheduleRetry(eq(4L), intThat(delay -> delay >= 15 && delay <= 300), eq("COMMENT_HTTP_429"), eq(5));

        verify(eventRepository).completeEvent(5L, "FAILED");

        verify(eventRepository).scheduleRetry(eq(6L), anyInt(), eq("WORKER_EXECUTION_ERROR"), eq(5));
        verify(eventRepository).completeEvent(6L, "FAILED");
    }

    @Test
    void shouldScheduleRetryWhenBlockedByPerAccountRateLimit() {
        var claimService = mock(WebhookEventClaimService.class);
        var eventRepository = mock(InstagramWebhookEventRepository.class);
        var executionService = mock(PrivateReplyExecutionService.class);
        var worker = new InstagramWebhookWorker(
                claimService, eventRepository, executionService, 10, 1, 120, 1);

        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "messagingEnabled", true);

        when(claimService.claimPendingBatch(eq(10), eq(120), anyString())).thenReturn(List.of(77L));
        when(executionService.executePrivateReply(77L))
                .thenReturn(new PrivateReplyExecutionResult(77L, null, "BLOCKED", "ACCOUNT_RATE_LIMITED"));
        when(eventRepository.findRetryCountById(77L)).thenReturn(0);
        when(eventRepository.scheduleRetry(eq(77L), anyInt(), eq("ACCOUNT_RATE_LIMITED"), eq(5))).thenReturn(1);

        worker.processPendingEvents();

        verify(eventRepository).scheduleRetry(eq(77L), intThat(delay -> delay >= 15 && delay <= 300),
                eq("ACCOUNT_RATE_LIMITED"), eq(5));
        verify(eventRepository, never()).completeEvent(77L, "FAILED");
    }

    @Test
    void shouldScheduleRetryWhenBlockedByMetaHttp429() {
        var claimService = mock(WebhookEventClaimService.class);
        var eventRepository = mock(InstagramWebhookEventRepository.class);
        var executionService = mock(PrivateReplyExecutionService.class);
        var worker = new InstagramWebhookWorker(
                claimService, eventRepository, executionService, 10, 1, 120, 1);

        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "messagingEnabled", true);

        when(claimService.claimPendingBatch(eq(10), eq(120), anyString())).thenReturn(List.of(88L));
        when(executionService.executePrivateReply(88L))
                .thenReturn(new PrivateReplyExecutionResult(88L, null, "BLOCKED", "META_HTTP_429"));
        when(eventRepository.findRetryCountById(88L)).thenReturn(0);
        when(eventRepository.scheduleRetry(eq(88L), anyInt(), eq("META_HTTP_429"), eq(5))).thenReturn(1);

        worker.processPendingEvents();

        verify(eventRepository).scheduleRetry(eq(88L), intThat(delay -> delay >= 15 && delay <= 300),
                eq("META_HTTP_429"), eq(5));
        verify(eventRepository, never()).completeEvent(88L, "FAILED");
    }

    @Test
    void shouldClaimAndProcessMultipleBatchesConcurrentlyWithVirtualThreads() {
        var claimService = mock(WebhookEventClaimService.class);
        var eventRepository = mock(InstagramWebhookEventRepository.class);
        var executionService = mock(PrivateReplyExecutionService.class);
        var worker = new InstagramWebhookWorker(
                claimService,
                eventRepository,
                executionService,
                2,
                4,
                120,
                3
        );

        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "messagingEnabled", true);

        Set<String> workerThreads = ConcurrentHashMap.newKeySet();

        when(claimService.claimPendingBatch(eq(2), eq(120), anyString()))
                .thenReturn(List.of(10L, 11L))
                .thenReturn(List.of(12L));

        when(executionService.executePrivateReply(anyLong())).thenAnswer(invocation -> {
            long id = invocation.getArgument(0);
            workerThreads.add(Thread.currentThread().getName());
            return new PrivateReplyExecutionResult(id, id * 10, "SENT", "META_MESSAGE_ACCEPTED");
        });

        try {
            worker.processPendingEvents();
        } finally {
            worker.shutdownExecutor();
        }

        verify(claimService, times(2)).claimPendingBatch(eq(2), eq(120), anyString());
        verify(eventRepository).completeEvent(10L, "PROCESSED");
        verify(eventRepository).completeEvent(11L, "PROCESSED");
        verify(eventRepository).completeEvent(12L, "PROCESSED");
        assertTrue(workerThreads.stream().anyMatch(name -> name.startsWith("webhook-worker-")));
    }
}
