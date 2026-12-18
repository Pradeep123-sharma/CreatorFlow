package com.autodm.service;

import com.autodm.repository.ActivityLogRepository;
import com.autodm.repository.FollowGateSessionRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;
import com.autodm.repository.MonthlyDmUsageAlertRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.*;

class DataRetentionServiceTest {

    @Test
    void shouldSkipCleanupWhenDisabledOrWebRole() {
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var deliveryRepo = mock(MessageDeliveryRepository.class);
        var jdbc = mock(JdbcTemplate.class);

        new DataRetentionService(eventRepo, deliveryRepo, jdbc, false, 30, 90, 500, "all")
                .cleanupExpiredRecords();
        new DataRetentionService(eventRepo, deliveryRepo, jdbc, true, 30, 90, 500, "web")
                .cleanupExpiredRecords();

        verifyNoInteractions(eventRepo, deliveryRepo, jdbc);
    }

    @Test
    void shouldDeleteExpiredRecordsInBoundedBatches() {
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var deliveryRepo = mock(MessageDeliveryRepository.class);
        var jdbc = mock(JdbcTemplate.class);

        when(eventRepo.deleteExpiredTerminalEvents(30, 500)).thenReturn(500, 120);
        when(deliveryRepo.deleteExpiredTerminalDeliveries(90, 500)).thenReturn(40);
        when(jdbc.update(anyString(), eq(500))).thenReturn(15);

        new DataRetentionService(eventRepo, deliveryRepo, jdbc, true, 30, 90, 500, "worker")
                .cleanupExpiredRecords();

        verify(eventRepo, times(2)).deleteExpiredTerminalEvents(30, 500);
        verify(deliveryRepo, times(1)).deleteExpiredTerminalDeliveries(90, 500);
        verify(jdbc, times(1)).update(contains("auth_rate_limits"), eq(500));
        verify(jdbc, times(1)).update(contains("auth_action_tokens"), eq(500));
    }

    @Test
    void shouldExpireFollowGateSessionsAndDeleteTemporaryAlertRecords() {
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var deliveryRepo = mock(MessageDeliveryRepository.class);
        var activityRepo = mock(ActivityLogRepository.class);
        var followGateRepo = mock(FollowGateSessionRepository.class);
        var usageAlertRepo = mock(MonthlyDmUsageAlertRepository.class);
        var jdbc = mock(JdbcTemplate.class);

        when(followGateRepo.expireOverdueSessions(200)).thenReturn(12);
        when(followGateRepo.deleteExpiredSessions(30, 200)).thenReturn(5);
        when(usageAlertRepo.deleteExpiredAlerts(365, 200)).thenReturn(2);

        new DataRetentionService(
                eventRepo, deliveryRepo, activityRepo, followGateRepo, usageAlertRepo, jdbc,
                true, 30, 90, 90, 30, 365, 200, "all"
        ).cleanupExpiredRecords();

        verify(activityRepo).deleteExpiredActivityLogs(90, 200);
        verify(followGateRepo).expireOverdueSessions(200);
        verify(followGateRepo).deleteExpiredSessions(30, 200);
        verify(usageAlertRepo).deleteExpiredAlerts(365, 200);
    }
}
