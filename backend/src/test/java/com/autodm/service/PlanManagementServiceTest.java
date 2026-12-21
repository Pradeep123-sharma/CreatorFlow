package com.autodm.service;

import com.autodm.dto.PlanEntitlementRequest;
import com.autodm.dto.PlanEntitlementsRequest;
import com.autodm.dto.PlanMetadataRequest;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlanManagementServiceTest {

    private static final String ADMIN_EMAIL = "admin@example.com";
    private AdminService adminService;
    private SubscriptionPlanRepository planRepository;
    private PlanEntitlementRepository entitlementRepository;
    private UserSubscriptionRepository subscriptionRepository;
    private PlanManagementService service;

    @BeforeEach
    void setUp() {
        adminService = mock(AdminService.class);
        planRepository = mock(SubscriptionPlanRepository.class);
        entitlementRepository = mock(PlanEntitlementRepository.class);
        subscriptionRepository = mock(UserSubscriptionRepository.class);
        service = new PlanManagementService(
                adminService,
                planRepository,
                entitlementRepository,
                subscriptionRepository
        );
    }

    @Test
    void shouldCreateAnUnpublishedDraftAndAuditIt() {
        when(planRepository.existsByName("Draft")).thenReturn(false);
        when(planRepository.saveAndFlush(any(SubscriptionPlan.class)))
                .thenAnswer(invocation -> {
                    SubscriptionPlan plan = invocation.getArgument(0);
                    plan.setId(42L);
                    return plan;
                });
        when(entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(42L))
                .thenReturn(List.of());

        var response = service.createDraft(
                new PlanMetadataRequest("Draft", "A draft", 0L, "USD", BillingInterval.MONTH, 1),
                ADMIN_EMAIL
        );

        assertEquals(42L, response.id());
        assertFalse(response.published());
        assertEquals(0L, response.priceMinor());
        verify(adminService).verifyActiveAdmin(ADMIN_EMAIL);
        verify(adminService).recordSubscriptionPlanAudit(
                ADMIN_EMAIL, "CREATE_SUBSCRIPTION_PLAN", 42L, "Created unpublished plan Draft"
        );
    }

    @Test
    void shouldListPublishedPlansFromThePublishedOnlyRepositoryQuery() {
        when(planRepository.findAllByPublishedTrueAndActiveTrueOrderByPriceMinorAscIdAsc()).thenReturn(List.of());

        assertTrue(service.listPublishedPlans().isEmpty());

        verify(planRepository).findAllByPublishedTrueAndActiveTrueOrderByPriceMinorAscIdAsc();
        verify(planRepository, never()).findAllByOrderByNameAsc();
    }

    @Test
    void shouldRejectInvalidCurrencyAndNegativePricing() {
        ResponseStatusException currencyError = assertThrows(ResponseStatusException.class,
                () -> service.createDraft(
                        new PlanMetadataRequest("Plan", null, 100L, "ZZZ", BillingInterval.MONTH, 1),
                        ADMIN_EMAIL
                ));
        assertEquals(HttpStatus.BAD_REQUEST, currencyError.getStatusCode());

        ResponseStatusException priceError = assertThrows(ResponseStatusException.class,
                () -> service.createDraft(
                        new PlanMetadataRequest("Plan", null, -1L, "USD", BillingInterval.MONTH, 1),
                        ADMIN_EMAIL
                ));
        assertEquals(HttpStatus.BAD_REQUEST, priceError.getStatusCode());
        verify(planRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRequireUnpublishingBeforeMetadataOrPricingEdits() {
        SubscriptionPlan published = plan(true);
        when(planRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(published));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updatePlan(7L, validMetadata("Updated"), ADMIN_EMAIL));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(planRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldUpdateCommercialTermsWithoutMutatingExistingSubscriptionSnapshots() {
        SubscriptionPlan draft = plan(false);
        UserSubscription existingSubscription = UserSubscription.builder()
                .priceMinor(500L)
                .currency("EUR")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .build();
        when(planRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(draft));
        when(planRepository.existsByNameAndIdNot("Updated", 7L)).thenReturn(false);
        when(planRepository.saveAndFlush(draft)).thenReturn(draft);
        when(entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(7L))
                .thenReturn(List.of());

        service.updatePlan(7L, validMetadata("Updated"), ADMIN_EMAIL);

        assertEquals(500L, existingSubscription.getPriceMinor());
        assertEquals("EUR", existingSubscription.getCurrency());
        assertEquals(BillingInterval.MONTH, existingSubscription.getBillingInterval());
        assertEquals(1, existingSubscription.getBillingIntervalCount());
        verifyNoInteractions(subscriptionRepository);
        verify(adminService).recordSubscriptionPlanAudit(
                ADMIN_EMAIL, "UPDATE_SUBSCRIPTION_PLAN", 7L, "Updated metadata and billing for plan Updated"
        );
    }

    @Test
    void shouldRejectUnknownAndIncorrectlyTypedEntitlements() {
        SubscriptionPlan draft = plan(false);
        when(planRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(draft));
        PlanEntitlementsRequest unknown = new PlanEntitlementsRequest(List.of(
                new PlanEntitlementRequest("unknown_key", EntitlementType.BOOLEAN, true, null)
        ));

        ResponseStatusException unknownError = assertThrows(ResponseStatusException.class,
                () -> service.replaceEntitlements(7L, unknown, ADMIN_EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, unknownError.getStatusCode());

        PlanEntitlementsRequest wrongType = new PlanEntitlementsRequest(List.of(
                new PlanEntitlementRequest("monthly_dm", EntitlementType.BOOLEAN, true, null)
        ));
        ResponseStatusException typeError = assertThrows(ResponseStatusException.class,
                () -> service.replaceEntitlements(7L, wrongType, ADMIN_EMAIL));
        assertEquals(HttpStatus.BAD_REQUEST, typeError.getStatusCode());

        verify(entitlementRepository, never()).deleteAllByPlanId(anyLong());
    }

    @Test
    void shouldRejectEntitlementChangesWhenAnySubscriptionReferencesThePlan() {
        SubscriptionPlan draft = plan(false);
        when(planRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(draft));
        when(subscriptionRepository.existsByPlan_Id(7L)).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.replaceEntitlements(
                        7L,
                        new PlanEntitlementsRequest(List.of()),
                        ADMIN_EMAIL
                ));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(entitlementRepository, never()).deleteAllByPlanId(anyLong());
    }

    @Test
    void shouldRequireEveryAllowlistedEntitlementBeforePublishing() {
        SubscriptionPlan draft = plan(false);
        when(planRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(draft));
        when(entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(7L))
                .thenReturn(List.of());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.publish(7L, ADMIN_EMAIL));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(planRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldPublishACompletePlanAndRecordAudit() {
        SubscriptionPlan draft = plan(false);
        when(planRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(draft));
        when(entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(7L))
                .thenReturn(completeEntitlements(draft));
        when(planRepository.saveAndFlush(draft)).thenReturn(draft);
        when(entitlementRepository.findAllByPlan_IdInOrderByPlan_IdAscEntitlementKeyAsc(List.of(7L)))
                .thenReturn(completeEntitlements(draft));

        var response = service.publish(7L, ADMIN_EMAIL);

        assertTrue(response.published());
        assertEquals(PlanFeatureKey.values().length, response.entitlements().size());
        verify(adminService).recordSubscriptionPlanAudit(
                ADMIN_EMAIL, "PUBLISH_SUBSCRIPTION_PLAN", 7L, "Published plan Plan 7"
        );
    }

    @Test
    void shouldNotDeletePublishedOrReferencedPlans() {
        SubscriptionPlan published = plan(true);
        when(planRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(published));
        ResponseStatusException publishedError = assertThrows(ResponseStatusException.class,
                () -> service.deleteDraft(7L, ADMIN_EMAIL));
        assertEquals(HttpStatus.CONFLICT, publishedError.getStatusCode());

        published.setPublished(false);
        when(subscriptionRepository.existsByPlan_Id(7L)).thenReturn(true);
        ResponseStatusException referencedError = assertThrows(ResponseStatusException.class,
                () -> service.deleteDraft(7L, ADMIN_EMAIL));
        assertEquals(HttpStatus.CONFLICT, referencedError.getStatusCode());
        verify(planRepository, never()).delete(any(SubscriptionPlan.class));
    }

    private PlanMetadataRequest validMetadata(String name) {
        return new PlanMetadataRequest(name, "A plan", 1200L, "USD", BillingInterval.MONTH, 1);
    }

    private SubscriptionPlan plan(boolean published) {
        return SubscriptionPlan.builder()
                .id(7L)
                .name("Plan 7")
                .description("A plan")
                .priceMinor(100L)
                .currency("USD")
                .billingInterval(BillingInterval.MONTH)
                .billingIntervalCount(1)
                .published(published)
                .build();
    }

    private List<PlanEntitlement> completeEntitlements(SubscriptionPlan plan) {
        List<PlanEntitlement> result = new ArrayList<>();
        for (PlanFeatureKey feature : PlanFeatureKey.values()) {
            result.add(PlanEntitlement.builder()
                    .id((long) result.size() + 1)
                    .plan(plan)
                    .entitlementKey(feature.key())
                    .entitlementType(feature.type())
                    .booleanValue(feature.type() == EntitlementType.BOOLEAN ? false : null)
                    .numericValue(feature.type() == EntitlementType.INTEGER ? 0L : null)
                    .build());
        }
        return result;
    }
}
