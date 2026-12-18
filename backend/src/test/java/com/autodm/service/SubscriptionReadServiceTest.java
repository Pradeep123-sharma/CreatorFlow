package com.autodm.service;

import com.autodm.dto.CurrentSubscriptionResponse;
import com.autodm.dto.SubscriptionUsageResponse;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubscriptionReadServiceTest {

    private UserRepository userRepository;
    private SubscriptionService subscriptionService;
    private EntitlementService entitlementService;
    private UsageQuotaService usageQuotaService;
    private SubscriptionReadService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        subscriptionService = mock(SubscriptionService.class);
        entitlementService = mock(EntitlementService.class);
        usageQuotaService = mock(UsageQuotaService.class);
        service = new SubscriptionReadService(
                userRepository,
                subscriptionService,
                entitlementService,
                usageQuotaService
        );
        when(userRepository.findByEmail("creator@example.com"))
                .thenReturn(Optional.of(User.builder().id(5L).email("creator@example.com").build()));
    }

    @Test
    void shouldReturnCurrentSubscriptionSnapshotAndItsEntitlements() {
        SubscriptionPlan currentPlan = SubscriptionPlan.builder()
                .id(9L)
                .name("Updated plan name")
                .priceMinor(9000L)
                .currency("USD")
                .billingInterval(BillingInterval.YEAR)
                .billingIntervalCount(1)
                .published(true)
                .build();
        UserSubscription subscription = UserSubscription.builder()
                .id(11L)
                .plan(currentPlan)
                .priceMinor(1299L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .status(SubscriptionStatus.ACTIVE)
                .startsAt(Instant.parse("2026-12-01T00:00:00Z"))
                .expiresAt(Instant.parse("2027-01-01T00:00:00Z"))
                .build();
        PlanEntitlement entitlement = PlanEntitlement.builder()
                .entitlementKey("monthly_dm")
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(50L)
                .build();
        when(subscriptionService.getCurrentActiveSubscription(5L))
                .thenReturn(Optional.of(subscription));
        when(entitlementService.getPlanEntitlements(5L))
                .thenReturn(EntitlementResult.available(List.of(entitlement)));

        CurrentSubscriptionResponse result = service.getCurrentSubscription("CREATOR@example.com");

        assertEquals("AVAILABLE", result.status());
        assertEquals(1299L, result.subscription().priceMinor());
        assertEquals("EUR", result.subscription().currency());
        assertEquals(BillingInterval.MONTH, result.subscription().billingInterval());
        assertEquals("Updated plan name", result.subscription().planName());
        assertEquals("monthly_dm", result.entitlements().getFirst().key());
        verify(subscriptionService).getCurrentActiveSubscription(5L);
    }

    @Test
    void shouldReturnExplicitNoSubscriptionResponse() {
        when(subscriptionService.getCurrentActiveSubscription(5L)).thenReturn(Optional.empty());

        CurrentSubscriptionResponse result = service.getCurrentSubscription("creator@example.com");

        assertEquals("NO_ACTIVE_SUBSCRIPTION", result.status());
        assertNull(result.subscription());
        assertTrue(result.entitlements().isEmpty());
        verifyNoInteractions(entitlementService);
    }

    @Test
    void shouldReadQuotaForPrincipalAndNotAClientSuppliedIdentity() {
        QuotaSnapshot snapshot = new QuotaSnapshot("2026-12", 50L, 10L, 2L, 38L);
        when(usageQuotaService.getUsage(5L, "monthly_dm"))
                .thenReturn(EntitlementResult.available(snapshot));

        SubscriptionUsageResponse result = service.getCurrentUsage("creator@example.com");

        assertEquals("AVAILABLE", result.status());
        assertEquals("2026-12", result.usageMonth());
        assertEquals(50L, result.limit());
        assertEquals(10L, result.used());
        assertEquals(2L, result.reserved());
        assertEquals(38L, result.remaining());
        verify(usageQuotaService).getUsage(5L, "monthly_dm");
    }
}
