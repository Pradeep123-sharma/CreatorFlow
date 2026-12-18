package com.autodm.service;

import com.autodm.dto.PlanEntitlementRequest;
import com.autodm.dto.PlanEntitlementResponse;
import com.autodm.dto.PlanEntitlementsRequest;
import com.autodm.dto.PlanMetadataRequest;
import com.autodm.dto.SubscriptionPlanResponse;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PlanManagementService {

    private final AdminService adminService;
    private final SubscriptionPlanRepository planRepository;
    private final PlanEntitlementRepository entitlementRepository;
    private final UserSubscriptionRepository subscriptionRepository;

    public PlanManagementService(
            AdminService adminService,
            SubscriptionPlanRepository planRepository,
            PlanEntitlementRepository entitlementRepository,
            UserSubscriptionRepository subscriptionRepository
    ) {
        this.adminService = adminService;
        this.planRepository = planRepository;
        this.entitlementRepository = entitlementRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> listAdminPlans(String adminEmail) {
        adminService.verifyActiveAdmin(adminEmail);
        List<SubscriptionPlan> plans = planRepository.findAllByOrderByNameAsc();
        return mapPlans(plans);
    }

    @Transactional(readOnly = true)
    public SubscriptionPlanResponse getAdminPlan(Long planId, String adminEmail) {
        adminService.verifyActiveAdmin(adminEmail);
        SubscriptionPlan plan = findPlan(planId);
        return toResponse(plan, entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(planId));
    }

    @Transactional
    public SubscriptionPlanResponse createDraft(PlanMetadataRequest request, String adminEmail) {
        adminService.verifyActiveAdmin(adminEmail);
        NormalizedMetadata metadata = validateMetadata(request);
        if (planRepository.existsByName(metadata.name())) {
            throw conflict("A plan with that name already exists");
        }

        SubscriptionPlan plan = SubscriptionPlan.builder()
                .name(metadata.name())
                .description(metadata.description())
                .priceMinor(metadata.priceMinor())
                .currency(metadata.currency())
                .billingInterval(metadata.billingInterval())
                .billingIntervalCount(metadata.billingIntervalCount())
                .published(false)
                .build();
        SubscriptionPlan saved = planRepository.saveAndFlush(plan);
        adminService.recordSubscriptionPlanAudit(
                adminEmail,
                "CREATE_SUBSCRIPTION_PLAN",
                saved.getId(),
                "Created unpublished plan " + saved.getName()
        );
        return toResponse(saved, List.of());
    }

    @Transactional
    public SubscriptionPlanResponse updatePlan(
            Long planId,
            PlanMetadataRequest request,
            String adminEmail
    ) {
        adminService.verifyActiveAdmin(adminEmail);
        SubscriptionPlan plan = findPlanForUpdate(planId);
        if (plan.isPublished()) {
            throw conflict("Unpublish the plan before editing its metadata or billing terms");
        }

        NormalizedMetadata metadata = validateMetadata(request);
        if (plan.isDefaultPlan() && metadata.priceMinor() != 0L) {
            throw conflict("Set another published zero-price plan as default before converting this plan to a paid plan");
        }
        if (planRepository.existsByNameAndIdNot(metadata.name(), planId)) {
            throw conflict("A plan with that name already exists");
        }

        plan.setName(metadata.name());
        plan.setDescription(metadata.description());
        plan.setPriceMinor(metadata.priceMinor());
        plan.setCurrency(metadata.currency());
        plan.setBillingInterval(metadata.billingInterval());
        plan.setBillingIntervalCount(metadata.billingIntervalCount());
        SubscriptionPlan saved = planRepository.saveAndFlush(plan);
        adminService.recordSubscriptionPlanAudit(
                adminEmail,
                "UPDATE_SUBSCRIPTION_PLAN",
                planId,
                "Updated metadata and billing for plan " + saved.getName()
        );
        return toResponse(saved, entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(planId));
    }

    @Transactional
    public SubscriptionPlanResponse replaceEntitlements(
            Long planId,
            PlanEntitlementsRequest request,
            String adminEmail
    ) {
        adminService.verifyActiveAdmin(adminEmail);
        SubscriptionPlan plan = findPlanForUpdate(planId);
        if (plan.isPublished()) {
            throw conflict("Unpublish the plan before editing entitlements");
        }
        if (subscriptionRepository.existsByPlan_Id(planId)) {
            throw conflict("Entitlements cannot change after subscriptions reference this plan");
        }
        if (request == null || request.entitlements() == null) {
            throw badRequest("Entitlements are required");
        }

        List<PlanEntitlement> entitlements = validateEntitlements(plan, request.entitlements());
        entitlementRepository.deleteAllByPlanId(planId);
        List<PlanEntitlement> saved = entitlementRepository.saveAllAndFlush(entitlements);
        adminService.recordSubscriptionPlanAudit(
                adminEmail,
                "UPDATE_PLAN_ENTITLEMENTS",
                planId,
                "Configured " + saved.size() + " entitlements for plan " + plan.getName()
        );
        return toResponse(plan, saved);
    }

    @Transactional
    public SubscriptionPlanResponse publish(Long planId, String adminEmail) {
        adminService.verifyActiveAdmin(adminEmail);
        SubscriptionPlan plan = findPlanForUpdate(planId);
        List<PlanEntitlement> entitlements =
                entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(planId);
        validatePublishable(plan, entitlements);
        if (!plan.isPublished()) {
            plan.setPublished(true);
            planRepository.saveAndFlush(plan);
            adminService.recordSubscriptionPlanAudit(
                    adminEmail,
                    "PUBLISH_SUBSCRIPTION_PLAN",
                    planId,
                    "Published plan " + plan.getName()
            );
        }
        return toResponse(plan, entitlements);
    }

    @Transactional
    public SubscriptionPlanResponse setDefaultPlan(Long planId, String adminEmail) {
        adminService.verifyActiveAdmin(adminEmail);
        var existingDefault = planRepository.findByDefaultPlanTrueForUpdate();
        SubscriptionPlan target = existingDefault
                .filter(existing -> existing.getId().equals(planId))
                .orElseGet(() -> findPlanForUpdate(planId));

        if (!target.isPublished()) {
            throw conflict("Only a published plan can be set as the default plan");
        }
        if (target.getPriceMinor() == null || target.getPriceMinor() != 0L) {
            throw conflict("Only a zero-price plan can be set as the default plan");
        }

        List<PlanEntitlement> entitlements =
                entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(planId);
        validatePublishable(target, entitlements);

        if (target.isDefaultPlan()) {
            return toResponse(target, entitlements);
        }

        if (existingDefault.isPresent()) {
            SubscriptionPlan previous = existingDefault.get();
            previous.setDefaultPlan(false);
            planRepository.saveAndFlush(previous);
        }

        target.setDefaultPlan(true);
        SubscriptionPlan saved = planRepository.saveAndFlush(target);
        adminService.recordSubscriptionPlanAudit(
                adminEmail,
                "SET_DEFAULT_SUBSCRIPTION_PLAN",
                planId,
                "Set default plan to " + saved.getName()
        );
        return toResponse(saved, entitlements);
    }

    @Transactional
    public SubscriptionPlanResponse unpublish(Long planId, String adminEmail) {
        adminService.verifyActiveAdmin(adminEmail);
        SubscriptionPlan plan = findPlanForUpdate(planId);
        if (plan.isDefaultPlan()) {
            throw conflict("Set another published zero-price plan as default before unpublishing this plan");
        }
        if (plan.isPublished()) {
            plan.setPublished(false);
            planRepository.saveAndFlush(plan);
            adminService.recordSubscriptionPlanAudit(
                    adminEmail,
                    "UNPUBLISH_SUBSCRIPTION_PLAN",
                    planId,
                    "Unpublished plan " + plan.getName()
            );
        }
        return toResponse(plan, entitlementRepository.findAllByPlan_IdOrderByEntitlementKeyAsc(planId));
    }

    @Transactional
    public void deleteDraft(Long planId, String adminEmail) {
        adminService.verifyActiveAdmin(adminEmail);
        SubscriptionPlan plan = findPlanForUpdate(planId);
        if (plan.isPublished()) {
            throw conflict("Unpublish the plan before deleting it");
        }
        if (plan.isDefaultPlan()) {
            throw conflict("Set another published zero-price plan as default before deleting this plan");
        }
        if (subscriptionRepository.existsByPlan_Id(planId)) {
            throw conflict("A plan referenced by subscription history cannot be deleted");
        }

        adminService.recordSubscriptionPlanAudit(
                adminEmail,
                "DELETE_SUBSCRIPTION_PLAN",
                planId,
                "Deleted unpublished plan " + plan.getName()
        );
        planRepository.delete(plan);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> listPublishedPlans() {
        return mapPlans(planRepository.findAllByPublishedTrueOrderByPriceMinorAscIdAsc());
    }

    private List<SubscriptionPlanResponse> mapPlans(List<SubscriptionPlan> plans) {
        if (plans.isEmpty()) {
            return List.of();
        }
        List<Long> planIds = plans.stream().map(SubscriptionPlan::getId).toList();
        Map<Long, List<PlanEntitlement>> entitlementsByPlan =
                entitlementRepository.findAllByPlan_IdInOrderByPlan_IdAscEntitlementKeyAsc(planIds)
                        .stream()
                        .collect(Collectors.groupingBy(
                                entitlement -> entitlement.getPlan().getId(),
                                HashMap::new,
                                Collectors.toList()
                        ));
        return plans.stream()
                .map(plan -> toResponse(plan, entitlementsByPlan.getOrDefault(plan.getId(), List.of())))
                .toList();
    }

    private List<PlanEntitlement> validateEntitlements(
            SubscriptionPlan plan,
            List<PlanEntitlementRequest> requests
    ) {
        List<PlanEntitlement> result = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (PlanEntitlementRequest request : requests) {
            PlanFeatureKey feature = validateEntitlementRequest(request);
            if (!keys.add(feature.key())) {
                throw badRequest("Duplicate entitlement key: " + feature.key());
            }
            result.add(PlanEntitlement.builder()
                    .plan(plan)
                    .entitlementKey(feature.key())
                    .entitlementType(feature.type())
                    .booleanValue(request.booleanValue())
                    .numericValue(request.numericValue())
                    .build());
        }
        return result;
    }

    private void validatePublishable(SubscriptionPlan plan, List<PlanEntitlement> entitlements) {
        validateMetadata(new PlanMetadataRequest(
                plan.getName(),
                plan.getDescription(),
                plan.getPriceMinor(),
                plan.getCurrency(),
                plan.getBillingInterval(),
                plan.getBillingIntervalCount()
        ));

        Map<String, PlanEntitlement> byKey = new HashMap<>();
        for (PlanEntitlement entitlement : entitlements) {
            PlanEntitlementRequest request = new PlanEntitlementRequest(
                    entitlement.getEntitlementKey(),
                    entitlement.getEntitlementType(),
                    entitlement.getBooleanValue(),
                    entitlement.getNumericValue()
            );
            validateEntitlementRequest(request);
            if (byKey.put(entitlement.getEntitlementKey(), entitlement) != null) {
                throw badRequest("Plan has duplicate entitlements");
            }
        }
        for (PlanFeatureKey feature : PlanFeatureKey.values()) {
            if (!byKey.containsKey(feature.key())) {
                throw badRequest("Plan is missing required entitlement: " + feature.key());
            }
        }
        if (byKey.size() != PlanFeatureKey.values().length) {
            throw badRequest("Plan contains unsupported entitlements");
        }
    }

    private PlanFeatureKey validateEntitlementRequest(PlanEntitlementRequest request) {
        if (request == null || request.key() == null || request.key().isBlank()
                || !request.key().equals(request.key().trim())) {
            throw badRequest("Entitlement key is required");
        }
        PlanFeatureKey feature = PlanFeatureKey.fromKey(request.key())
                .orElseThrow(() -> badRequest("Unsupported entitlement key: " + request.key()));
        if (request.type() != feature.type()) {
            throw badRequest("Entitlement type does not match key " + feature.key());
        }
        if (feature.type() == EntitlementType.BOOLEAN) {
            if (request.booleanValue() == null || request.numericValue() != null) {
                throw badRequest("Boolean entitlements require only a boolean value");
            }
        } else if (request.numericValue() == null || request.numericValue() < 0
                || request.booleanValue() != null) {
            throw badRequest("Numeric entitlements require only a non-negative numeric value");
        }
        return feature;
    }

    private NormalizedMetadata validateMetadata(PlanMetadataRequest request) {
        if (request == null
                || request.name() == null || request.name().isBlank()
                || request.name().trim().length() > 100
                || request.priceMinor() == null || request.priceMinor() < 0
                || request.currency() == null || !request.currency().matches("[A-Z]{3}")
                || request.billingInterval() == null
                || request.billingIntervalCount() <= 0
                || (request.description() != null && request.description().length() > 2000)) {
            throw badRequest("Plan metadata is invalid");
        }
        try {
            Currency.getInstance(request.currency());
        } catch (IllegalArgumentException ex) {
            throw badRequest("Currency must be a recognized uppercase ISO currency code");
        }
        return new NormalizedMetadata(
                request.name().trim(),
                request.description() == null || request.description().isBlank()
                        ? null
                        : request.description().trim(),
                request.priceMinor(),
                request.currency(),
                request.billingInterval(),
                request.billingIntervalCount()
        );
    }

    private SubscriptionPlan findPlan(Long planId) {
        if (planId == null || planId <= 0) {
            throw badRequest("Plan ID must be positive");
        }
        return planRepository.findById(planId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));
    }

    private SubscriptionPlan findPlanForUpdate(Long planId) {
        if (planId == null || planId <= 0) {
            throw badRequest("Plan ID must be positive");
        }
        return planRepository.findByIdForUpdate(planId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));
    }

    private SubscriptionPlanResponse toResponse(
            SubscriptionPlan plan,
            List<PlanEntitlement> entitlements
    ) {
        return new SubscriptionPlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getDescription(),
                plan.getPriceMinor(),
                plan.getCurrency(),
                plan.getBillingInterval(),
                plan.getBillingIntervalCount(),
                plan.isPublished(),
                plan.isDefaultPlan(),
                entitlements.stream()
                        .map(entitlement -> new PlanEntitlementResponse(
                                entitlement.getEntitlementKey(),
                                entitlement.getEntitlementType(),
                                entitlement.getBooleanValue(),
                                entitlement.getNumericValue()
                        ))
                        .toList()
        );
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private record NormalizedMetadata(
            String name,
            String description,
            Long priceMinor,
            String currency,
            BillingInterval billingInterval,
            int billingIntervalCount
    ) {
    }
}
