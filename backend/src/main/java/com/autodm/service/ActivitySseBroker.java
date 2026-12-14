package com.autodm.service;

import com.autodm.dto.AccountMonthlyDmUsageResponse;
import com.autodm.dto.ActivityFeedResponse;
import com.autodm.dto.ActivityLogResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Service
public class ActivitySseBroker {

    private static final long EMITTER_TIMEOUT_MS = 30L * 60L * 1000L;

    private final Map<Long, CopyOnWriteArrayList<SseEmitter>> emittersByUser = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long userId, ActivityFeedResponse initialSnapshot) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        CopyOnWriteArrayList<SseEmitter> userEmitters = emittersByUser.computeIfAbsent(
                userId,
                ignored -> new CopyOnWriteArrayList<>()
        );
        userEmitters.add(emitter);

        Runnable cleanup = () -> removeEmitter(userId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> {
            cleanup.run();
            emitter.complete();
        });
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("snapshot")
                    .data(initialSnapshot, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ex) {
            cleanup.run();
            emitter.completeWithError(ex);
        }

        return emitter;
    }

    public void publishActivity(Long userId, ActivityLogResponse activity) {
        if (userId == null || activity == null) {
            return;
        }
        CopyOnWriteArrayList<SseEmitter> userEmitters = emittersByUser.get(userId);
        if (userEmitters == null || userEmitters.isEmpty()) {
            return;
        }

        for (SseEmitter emitter : userEmitters) {
            try {
                emitter.send(SseEmitter.event()
                        .id(String.valueOf(activity.id()))
                        .name("activity")
                        .data(activity, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                removeEmitter(userId, emitter);
            }
        }
    }

    public void publishMonthlyUsage(
            Long userId,
            String currentMonth,
            long monthlyDmCount,
            List<AccountMonthlyDmUsageResponse> monthlyDmUsageByAccount
    ) {
        if (userId == null) {
            return;
        }
        CopyOnWriteArrayList<SseEmitter> userEmitters = emittersByUser.get(userId);
        if (userEmitters == null || userEmitters.isEmpty()) {
            return;
        }

        Map<String, Object> payload = Map.of(
                "currentMonth", currentMonth,
                "monthlyDmCount", monthlyDmCount,
                "monthlyDmUsageByAccount", monthlyDmUsageByAccount
        );

        for (SseEmitter emitter : userEmitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name("usage")
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                removeEmitter(userId, emitter);
            }
        }
    }

    @Scheduled(fixedDelay = 25_000L)
    public void sendHeartbeats() {
        if (emittersByUser.isEmpty()) {
            return;
        }
        emittersByUser.forEach((userId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().comment("heartbeat"));
                } catch (IOException | IllegalStateException ex) {
                    removeEmitter(userId, emitter);
                }
            }
        });
    }

    public int activeSubscriberCount(Long userId) {
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByUser.get(userId);
        return emitters == null ? 0 : emitters.size();
    }

    private void removeEmitter(Long userId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByUser.get(userId);
        if (emitters == null) {
            return;
        }
        emitters.remove(emitter);
        if (emitters.isEmpty()) {
            emittersByUser.remove(userId, emitters);
        }
    }
}
