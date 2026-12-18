package com.autodm.service;

import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SubscriptionServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-31T12:00:00Z");

    private UserRepository userRepository;
    private SubscriptionPlanRepository planRepository;
    private UserSubscriptionRepository subscriptionRepository;
    private SubscriptionService subscriptionService;

    private User user;
    private SubscriptionPlan plan;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        planRepository = mock(SubscriptionPlanRepository.class);
        subscriptionRepository = mock(UserSubscriptionRepository.class);
        subscriptionService = new SubscriptionService(
                userRepository,
                planRepository,
                subscriptionRepository,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        user = User.builder().id(10L).email("creator@example.com").build();
        plan = SubscriptionPlan.builder()
                .id(20L)
                .name("test-plan")
                .priceMinor(1299L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(true)
                .build();

        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(user));
        when(planRepository.findByIdAndPublishedTrue(20L)).thenReturn(Optional.of(plan));
        when(subscriptionRepository.findCurrentByUserId(
                10L, SubscriptionStatus.ACTIVE, NOW)).thenReturn(List.of());
        when(subscriptionRepository.saveAndFlush(any(UserSubscription.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldAssignPublishedPlanUsingDatabasePriceAndBillingTerms() {
        UserSubscription subscription = subscriptionService.assignPublishedPlan(10L, 20L);

        assertEquals(user, subscription.getUser());
        assertEquals(plan, subscription.getPlan());
        assertEquals(1299L, subscription.getPriceMinor());
        assertEquals("EUR", subscription.getCurrency());
        assertEquals(BillingInterval.MONTH, subscription.getBillingInterval());
        assertEquals(1, subscription.getBillingIntervalCount());
        assertEquals(SubscriptionStatus.ACTIVE, subscription.getStatus());
        assertEquals(NOW, subscription.getStartsAt());
        assertEquals(Instant.parse("2026-02-28T12:00:00Z"), subscription.getExpiresAt());
        verify(userRepository).findByIdForUpdate(10L);
        verify(subscriptionRepository).expireActiveSubscriptionsForUser(10L, NOW);
    }

    @Test
    void shouldTruncateSubscriptionStartToDatabaseTimestampPrecision() {
        SubscriptionService serviceWithSubsecondClock = new SubscriptionService(
                userRepository,
                planRepository,
                subscriptionRepository,
                Clock.fixed(NOW.plusMillis(950), ZoneOffset.UTC)
        );

        UserSubscription subscription = serviceWithSubsecondClock.assignPublishedPlan(10L, 20L);

        assertEquals(NOW, subscription.getStartsAt());
        assertEquals(Instant.parse("2026-02-28T12:00:00Z"), subscription.getExpiresAt());
        verify(subscriptionRepository).expireActiveSubscriptionsForUser(10L, NOW.plusMillis(950));
        verify(subscriptionRepository).findOverlappingActiveByUserId(
                10L,
                NOW.plusMillis(950),
                Instant.parse("2026-02-28T12:00:00Z")
        );
    }

    @Test
    void shouldCalculateExpiryForEachSupportedBillingInterval() {
        List<BillingInterval> intervals = List.of(
                BillingInterval.DAY,
                BillingInterval.WEEK,
                BillingInterval.MONTH,
                BillingInterval.YEAR
        );
        List<Instant> expectedExpiries = List.of(
                Instant.parse("2026-02-02T12:00:00Z"),
                Instant.parse("2026-02-14T12:00:00Z"),
                Instant.parse("2026-03-31T12:00:00Z"),
                Instant.parse("2028-01-31T12:00:00Z")
        );

        for (int i = 0; i < intervals.size(); i++) {
            plan.setBillingInterval(intervals.get(i));
            plan.setBillingIntervalCount(2);

            UserSubscription subscription = subscriptionService.assignPublishedPlan(10L, 20L);

            assertEquals(expectedExpiries.get(i), subscription.getExpiresAt());
        }
    }

    @Test
    void shouldRejectMissingOrUnpublishedPlans() {
        when(planRepository.findByIdAndPublishedTrue(20L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> subscriptionService.assignPublishedPlan(10L, 20L)
        );

        assertEquals(HttpStatus.NOT_FOUND.value(), exception.getStatusCode().value());
        verify(subscriptionRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectInvalidBillingDetails() {
        plan.setBillingIntervalCount(0);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> subscriptionService.assignPublishedPlan(10L, 20L)
        );

        assertEquals(HttpStatus.BAD_REQUEST.value(), exception.getStatusCode().value());
        verify(subscriptionRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectAnExistingActiveSubscription() {
        UserSubscription existing = UserSubscription.builder()
                .id(30L)
                .user(user)
                .plan(plan)
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(NOW.plusSeconds(60))
                .expiresAt(NOW.plusSeconds(120))
                .build();
        when(subscriptionRepository.findOverlappingActiveByUserId(
                10L, NOW, Instant.parse("2026-02-28T12:00:00Z"))).thenReturn(List.of(existing));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> subscriptionService.assignPublishedPlan(10L, 20L)
        );

        assertEquals(HttpStatus.CONFLICT.value(), exception.getStatusCode().value());
        verify(subscriptionRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldReturnNoCurrentSubscriptionAtTheExpiryBoundary() {
        when(subscriptionRepository.findCurrentByUserId(
                10L, SubscriptionStatus.ACTIVE, NOW)).thenReturn(List.of());

        assertTrue(subscriptionService.getCurrentActiveSubscription(10L).isEmpty());
        verify(subscriptionRepository).findCurrentByUserId(10L, SubscriptionStatus.ACTIVE, NOW);
    }

    @Test
    void shouldReportOnlyRowsChangedWhenExpiringSubscriptions() {
        when(subscriptionRepository.expireActiveSubscriptions(NOW)).thenReturn(1, 0);

        assertEquals(1, subscriptionService.expireSubscriptions());
        assertEquals(0, subscriptionService.expireSubscriptions());
    }
}
