package com.autodm.controller;

import com.autodm.dto.PlanEntitlementsRequest;
import com.autodm.dto.PlanMetadataRequest;
import com.autodm.dto.SubscriptionPlanResponse;
import com.autodm.service.PlanManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/plans")
@RequiredArgsConstructor
public class AdminPlanController {

    private final PlanManagementService planManagementService;

    @GetMapping
    public ResponseEntity<List<SubscriptionPlanResponse>> listPlans(Principal principal) {
        return ok(planManagementService.listAdminPlans(principal.getName()));
    }

    @GetMapping("/{planId}")
    public ResponseEntity<SubscriptionPlanResponse> getPlan(
            @PathVariable Long planId,
            Principal principal
    ) {
        return ok(planManagementService.getAdminPlan(planId, principal.getName()));
    }

    @PostMapping
    public ResponseEntity<SubscriptionPlanResponse> createDraft(
            @Valid @RequestBody PlanMetadataRequest request,
            Principal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(planManagementService.createDraft(request, principal.getName()));
    }

    @PutMapping("/{planId}")
    public ResponseEntity<SubscriptionPlanResponse> updatePlan(
            @PathVariable Long planId,
            @Valid @RequestBody PlanMetadataRequest request,
            Principal principal
    ) {
        return ok(planManagementService.updatePlan(planId, request, principal.getName()));
    }

    @PutMapping("/{planId}/entitlements")
    public ResponseEntity<SubscriptionPlanResponse> replaceEntitlements(
            @PathVariable Long planId,
            @Valid @RequestBody PlanEntitlementsRequest request,
            Principal principal
    ) {
        return ok(planManagementService.replaceEntitlements(planId, request, principal.getName()));
    }

    @PostMapping("/{planId}/publish")
    public ResponseEntity<SubscriptionPlanResponse> publish(
            @PathVariable Long planId,
            Principal principal
    ) {
        return ok(planManagementService.publish(planId, principal.getName()));
    }

    @PostMapping("/{planId}/unpublish")
    public ResponseEntity<SubscriptionPlanResponse> unpublish(
            @PathVariable Long planId,
            Principal principal
    ) {
        return ok(planManagementService.unpublish(planId, principal.getName()));
    }

    @PostMapping("/{planId}/activate")
    public ResponseEntity<SubscriptionPlanResponse> activate(
            @PathVariable Long planId,
            Principal principal
    ) {
        return ok(planManagementService.activate(planId, principal.getName()));
    }

    @PostMapping("/{planId}/deactivate")
    public ResponseEntity<SubscriptionPlanResponse> deactivate(
            @PathVariable Long planId,
            Principal principal
    ) {
        return ok(planManagementService.deactivate(planId, principal.getName()));
    }

    @PostMapping("/{planId}/default")
    public ResponseEntity<SubscriptionPlanResponse> setDefaultPlan(
            @PathVariable Long planId,
            Principal principal
    ) {
        return ok(planManagementService.setDefaultPlan(planId, principal.getName()));
    }

    @DeleteMapping("/{planId}/default")
    public ResponseEntity<SubscriptionPlanResponse> clearDefaultPlan(
            @PathVariable Long planId,
            Principal principal
    ) {
        return ok(planManagementService.clearDefaultPlan(planId, principal.getName()));
    }

    @DeleteMapping("/{planId}")
    public ResponseEntity<Void> deleteDraft(
            @PathVariable Long planId,
            Principal principal
    ) {
        planManagementService.deleteDraft(planId, principal.getName());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private <T> ResponseEntity<T> ok(T body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(body);
    }
}
