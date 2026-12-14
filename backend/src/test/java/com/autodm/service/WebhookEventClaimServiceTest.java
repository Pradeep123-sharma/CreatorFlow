package com.autodm.service;

import com.autodm.repository.InstagramWebhookEventRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebhookEventClaimServiceTest {

    @Test
    void shouldClaimAndLeaseNonEmptyBatch() {
        var repo = mock(InstagramWebhookEventRepository.class);
        var service = new WebhookEventClaimService(repo);

        when(repo.findClaimablePendingEventIds(25)).thenReturn(List.of(1L, 2L, 3L));

        List<Long> claimed = service.claimPendingBatch(25, 120, "worker-a");

        assertEquals(List.of(1L, 2L, 3L), claimed);
        verify(repo).findClaimablePendingEventIds(25);
        verify(repo).leaseEvents(List.of(1L, 2L, 3L), 120, "worker-a");
    }

    @Test
    void shouldNotLeaseWhenNoClaimableEvents() {
        var repo = mock(InstagramWebhookEventRepository.class);
        var service = new WebhookEventClaimService(repo);

        when(repo.findClaimablePendingEventIds(25)).thenReturn(List.of());

        List<Long> claimed = service.claimPendingBatch(25, 120, "worker-a");

        assertTrue(claimed.isEmpty());
        verify(repo).findClaimablePendingEventIds(25);
        verify(repo, never()).leaseEvents(anyList(), anyInt(), anyString());
    }
}
