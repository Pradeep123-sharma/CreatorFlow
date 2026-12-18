package com.autodm.service;

import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.EntitlementType;
import com.autodm.repository.PlanEntitlementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EntitlementServiceTest {

    private SubscriptionService subscriptionService;
    private PlanEntitlementRepository entitlementRepository;
    private EntitlementService entitlementService;
    private UserSubscription subscription;

    @BeforeEach
    void setUp() {
        subscriptionService = mock(SubscriptionService.class);
        entitlementRepository = mock(PlanEntitlementRepository.class);
        entitlementService = new EntitlementService(subscriptionService, entitlementRepository);

        SubscriptionPlan plan = SubscriptionPlan.builder().id(20L).build();
        subscription = UserSubscription.builder().plan(plan).build();
        when(subscriptionService.getCurrentActiveSubscription(10L))
                .thenReturn(Optional.of(subscription));
    }

    @Test
    void shouldRetrieveAllEntitlementsForTheCurrentPlan() {
        List<PlanEntitlement> entitlements = List.of(
                PlanEntitlement.builder()
                        .entitlementKey("feature.enabled")
                        .entitlementType(EntitlementType.BOOLEAN)
                        .booleanValue(true)
                        .build()
        );
        when(entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(20L))
                .thenReturn(entitlements);

        EntitlementResult<List<PlanEntitlement>> result =
                entitlementService.getPlanEntitlements(10L);

        assertEquals(EntitlementResult.Status.AVAILABLE, result.status());
        assertEquals(entitlements, result.value().orElseThrow());
    }

    @Test
    void shouldReturnBooleanFeaturePermission() {
        PlanEntitlement feature = PlanEntitlement.builder()
                .entitlementType(EntitlementType.BOOLEAN)
                .booleanValue(false)
                .build();
        when(entitlementRepository.findByPlan_IdAndEntitlementKey(20L, "feature.enabled"))
                .thenReturn(Optional.of(feature));

        EntitlementResult<Boolean> result = entitlementService.hasFeature(10L, "feature.enabled");

        assertEquals(EntitlementResult.Status.AVAILABLE, result.status());
        assertEquals(false, result.value().orElseThrow());
    }

    @Test
    void shouldReturnNumericLimitsIncludingZero() {
        PlanEntitlement limit = PlanEntitlement.builder()
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(0L)
                .build();
        when(entitlementRepository.findByPlan_IdAndEntitlementKey(20L, "feature.limit"))
                .thenReturn(Optional.of(limit));

        EntitlementResult<Long> result = entitlementService.getNumericLimit(10L, "feature.limit");

        assertEquals(EntitlementResult.Status.AVAILABLE, result.status());
        assertEquals(0L, result.value().orElseThrow());
    }

    @Test
    void shouldDistinguishMissingEntitlementsAndTypeMismatches() {
        when(entitlementRepository.findByPlan_IdAndEntitlementKey(20L, "missing"))
                .thenReturn(Optional.empty());
        when(entitlementRepository.findByPlan_IdAndEntitlementKey(20L, "wrong-type"))
                .thenReturn(Optional.of(PlanEntitlement.builder()
                        .entitlementType(EntitlementType.INTEGER)
                        .numericValue(5L)
                        .build()));

        assertEquals(
                EntitlementResult.Status.MISSING_ENTITLEMENT,
                entitlementService.getNumericLimit(10L, "missing").status()
        );
        assertEquals(
                EntitlementResult.Status.TYPE_MISMATCH,
                entitlementService.hasFeature(10L, "wrong-type").status()
        );
    }

    @Test
    void shouldReturnNoSubscriptionForAbsentOrExpiredSubscriptions() {
        when(subscriptionService.getCurrentActiveSubscription(10L)).thenReturn(Optional.empty());

        EntitlementResult<Long> result = entitlementService.getNumericLimit(10L, "feature.limit");

        assertEquals(EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION, result.status());
        assertTrue(result.value().isEmpty());
        verifyNoInteractions(entitlementRepository);
    }

    @Test
    void shouldRejectInvalidEntitlementKeys() {
        assertThrows(IllegalArgumentException.class,
                () -> entitlementService.hasFeature(10L, " "));
        assertThrows(IllegalArgumentException.class,
                () -> entitlementService.getNumericLimit(10L, " " + "x".repeat(100)));
    }
}
