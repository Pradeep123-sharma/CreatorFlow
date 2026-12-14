package com.autodm.service;

import com.autodm.repository.InstagramWebhookEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


@Service
@RequiredArgsConstructor
public class WebhookEventClaimService {

    private final InstagramWebhookEventRepository eventRepository;

    @Transactional
    public List<Long> claimPendingBatch(int batchSize, int leaseSeconds, String workerId) {
        if (batchSize <= 0 || leaseSeconds <= 0) {
            return List.of();
        }
        List<Long> eventIds = eventRepository.findClaimablePendingEventIds(batchSize);
        if (eventIds.isEmpty()) {
            return List.of();
        }
        eventRepository.leaseEvents(eventIds, leaseSeconds, workerId);
        return eventIds;
    }
}
