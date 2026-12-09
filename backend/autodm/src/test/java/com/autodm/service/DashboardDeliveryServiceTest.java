package com.autodm.service;

import com.autodm.entity.User;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DashboardDeliveryServiceTest {

    @Test
    void shouldAggregateDashboardSummaryUsingGroupedQueries() {
        var userRepo = mock(UserRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        var ruleRepo = mock(AutomationRuleRepository.class);
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var deliveryRepo = mock(MessageDeliveryRepository.class);

        var service = new DashboardDeliveryService(
                userRepo, accountRepo, ruleRepo, eventRepo, deliveryRepo
        );

        User user = new User();
        user.setId(42L);
        user.setEmail("creator@example.com");

        when(userRepo.findByEmail("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepo.countByUserId(42L)).thenReturn(2L);
        when(ruleRepo.countRuleStatsByUserId(42L)).thenReturn(new AutomationRuleRepository.RuleCountProjection() {
            @Override
            public long getTotalRules() {
                return 5L;
            }

            @Override
            public long getActiveRules() {
                return 3L;
            }
        });

        when(eventRepo.countGroupedByStatusForUser(42L)).thenReturn(List.of(
                eventRow(WebhookEventStatus.PROCESSED, 10L),
                eventRow(WebhookEventStatus.SKIPPED, 4L),
                eventRow(WebhookEventStatus.FAILED, 1L),
                eventRow(WebhookEventStatus.PENDING, 2L)
        ));

        when(deliveryRepo.countGroupedByStatusForUser(42L)).thenReturn(List.of(
                deliveryRow(MessageDeliveryStatus.SENT, 10L),
                deliveryRow(MessageDeliveryStatus.FAILED, 1L),
                deliveryRow(MessageDeliveryStatus.UNKNOWN, 1L),
                deliveryRow(MessageDeliveryStatus.SKIPPED, 2L),
                deliveryRow(MessageDeliveryStatus.PROCESSING, 1L)
        ));

        when(deliveryRepo.findHistoryForUser(eq(42L), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        var summary = service.getDashboardSummary("creator@example.com");

        assertEquals(2L, summary.connectedAccountsCount());
        assertEquals(5L, summary.totalRulesCount());
        assertEquals(3L, summary.activeRulesCount());
        assertEquals(17L, summary.totalWebhookEventsCount());
        assertEquals(10L, summary.processedWebhookEventsCount());
        assertEquals(4L, summary.skippedWebhookEventsCount());
        assertEquals(1L, summary.failedWebhookEventsCount());
        assertEquals(2L, summary.pendingWebhookEventsCount());
        assertEquals(10L, summary.acceptedRepliesCount());
        assertEquals(1L, summary.failedDeliveriesCount());
        assertEquals(1L, summary.unknownDeliveriesCount());
        assertEquals(2L, summary.skippedDeliveriesCount());
        assertEquals(1L, summary.pendingDeliveriesCount());

        verify(eventRepo, times(1)).countGroupedByStatusForUser(42L);
        verify(deliveryRepo, times(1)).countGroupedByStatusForUser(42L);
        verify(eventRepo, never()).countByUser_IdAndStatus(anyLong(), any());
        verify(deliveryRepo, never()).countByUser_IdAndStatus(anyLong(), any());
    }

    private static InstagramWebhookEventRepository.StatusCountProjection eventRow(
            WebhookEventStatus status, long total) {
        return new InstagramWebhookEventRepository.StatusCountProjection() {
            @Override
            public WebhookEventStatus getStatus() {
                return status;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    private static MessageDeliveryRepository.StatusCountProjection deliveryRow(
            MessageDeliveryStatus status, long total) {
        return new MessageDeliveryRepository.StatusCountProjection() {
            @Override
            public MessageDeliveryStatus getStatus() {
                return status;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }
}
