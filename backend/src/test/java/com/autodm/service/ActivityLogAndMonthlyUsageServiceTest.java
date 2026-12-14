package com.autodm.service;

import com.autodm.dto.ActivityFeedResponse;
import com.autodm.dto.ActivityLogResponse;
import com.autodm.entity.ActivityLog;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.MonthlyDmUsage;
import com.autodm.entity.User;
import com.autodm.enums.ActivityEventType;
import com.autodm.repository.ActivityLogRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MonthlyDmUsageRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ActivityLogAndMonthlyUsageServiceTest {

    @Test
    void shouldPersistActivityAndPublishSseOnDmSent() {
        var activityRepo = mock(ActivityLogRepository.class);
        var userRepo = mock(UserRepository.class);
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var usageRepo = mock(MonthlyDmUsageRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        var sseBroker = mock(ActivitySseBroker.class);

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);
        var usageService = new MonthlyDmUsageService(usageRepo, accountRepo, fixedClock);
        var service = new ActivityLogService(activityRepo, userRepo, eventRepo, usageService, sseBroker);

        when(activityRepo.saveAndFlush(any(ActivityLog.class))).thenAnswer(inv -> {
            ActivityLog log = inv.getArgument(0);
            log.setId(77L);
            log.setCreatedAt(Instant.parse("2026-12-10T10:00:00Z"));
            return log;
        });

        InstagramAccount acc = InstagramAccount.builder()
                .id(5L)
                .igUserId("ig-5")
                .username("creator_a")
                .build();
        when(accountRepo.findAllByUserId(1L)).thenReturn(List.of(acc));
        when(usageRepo.findAllByUserIdAndUsageMonth(1L, "2026-12")).thenReturn(List.of(
                MonthlyDmUsage.builder().userId(1L).instagramAccountId(5L).usageMonth("2026-12").sentCount(3L).build()
        ));

        service.record(
                1L, 5L, "ig-5", "creator_a", 9L, "Welcome Rule",
                22L, "c-1", "fan_abhay", "LINK",
                ActivityEventType.DM_SENT, "DM sent via Instagram"
        );

        verify(activityRepo).saveAndFlush(argThat(a ->
                a.getEventType() == ActivityEventType.DM_SENT
                        && "fan_abhay".equals(a.getCommenterUsername())
                        && "creator_a".equals(a.getInstagramUsername())
        ));
        verify(sseBroker).publishActivity(eq(1L), argThat(resp ->
                resp.id().equals(77L)
                        && resp.eventType() == ActivityEventType.DM_SENT
                        && "fan_abhay".equals(resp.commenterUsername())
        ));
        verify(sseBroker).publishMonthlyUsage(eq(1L), eq("2026-12"), eq(3L), argThat(list ->
                list.size() == 1 && list.get(0).sentCount() == 3L && "creator_a".equals(list.get(0).username())
        ));
    }

    @Test
    void shouldReturnPerAccountMonthlyUsageAndSinceIdFeed() {
        var activityRepo = mock(ActivityLogRepository.class);
        var userRepo = mock(UserRepository.class);
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var usageRepo = mock(MonthlyDmUsageRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        var sseBroker = mock(ActivitySseBroker.class);

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);
        var usageService = new MonthlyDmUsageService(usageRepo, accountRepo, fixedClock);
        var service = new ActivityLogService(activityRepo, userRepo, eventRepo, usageService, sseBroker);

        User user = User.builder().id(10L).email("creator@example.com").build();
        when(userRepo.findByEmail("creator@example.com")).thenReturn(Optional.of(user));

        ActivityLog row = ActivityLog.builder()
                .id(15L)
                .userId(10L)
                .instagramAccountId(100L)
                .instagramUsername("brand_one")
                .commenterUsername("commenter_xyz")
                .eventType(ActivityEventType.GATE_BLOCKED)
                .details("Follow gate prompt sent")
                .createdAt(Instant.parse("2026-12-10T09:59:00Z"))
                .build();
        when(activityRepo.findSinceForUser(eq(10L), eq(10L), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(List.of(row));

        InstagramAccount acc1 = InstagramAccount.builder().id(100L).igUserId("ig-100").username("brand_one").build();
        InstagramAccount acc2 = InstagramAccount.builder().id(200L).igUserId("ig-200").username("brand_two").build();
        when(accountRepo.findAllByUserId(10L)).thenReturn(List.of(acc1, acc2));
        when(usageRepo.findAllByUserIdAndUsageMonth(10L, "2026-12")).thenReturn(List.of(
                MonthlyDmUsage.builder().userId(10L).instagramAccountId(100L).usageMonth("2026-12").sentCount(7L).build()
        ));

        ActivityFeedResponse feed = service.getActivityFeed("creator@example.com", 10L, null, null, 25);

        assertEquals(1, feed.items().size());
        assertEquals(15L, feed.latestId());
        assertEquals("2026-12", feed.currentMonth());
        assertEquals(7L, feed.monthlyDmCount());
        assertEquals(2, feed.monthlyDmUsageByAccount().size());
        assertEquals(7L, feed.monthlyDmUsageByAccount().get(0).sentCount());
        assertEquals(0L, feed.monthlyDmUsageByAccount().get(1).sentCount());
    }

    @Test
    void shouldSubscribeAndBroadcastOverSseBroker() {
        ActivitySseBroker broker = new ActivitySseBroker();
        ActivityFeedResponse snapshot = new ActivityFeedResponse(List.of(), 0L, "2026-12", 0L, List.of());

        var emitter = broker.subscribe(42L, snapshot);
        assertNotNull(emitter);
        assertEquals(1, broker.activeSubscriberCount(42L));

        broker.publishActivity(42L, new ActivityLogResponse(
                1L, 5L, "creator_a", 2L, "Rule", 3L, "c-1", "fan_user", "LINK",
                ActivityEventType.COMMENT_RECEIVED, "Comment received", Instant.now()
        ));

        assertEquals(1, broker.activeSubscriberCount(42L));
    }
}
