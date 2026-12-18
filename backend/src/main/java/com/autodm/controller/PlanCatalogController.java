package com.autodm.controller;

import com.autodm.dto.SubscriptionPlanResponse;
import com.autodm.service.PlanManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanCatalogController {

    private final PlanManagementService planManagementService;

    @GetMapping
    public ResponseEntity<List<SubscriptionPlanResponse>> listPublishedPlans() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(planManagementService.listPublishedPlans());
    }
}
