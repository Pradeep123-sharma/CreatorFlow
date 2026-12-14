package com.autodm.controller;

import com.autodm.dto.DashboardSummaryResponse;
import com.autodm.service.DashboardDeliveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardDeliveryService dashboardDeliveryService;

    @GetMapping("/summary")
    public ResponseEntity<DashboardSummaryResponse> summary(Principal principal) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(dashboardDeliveryService.getDashboardSummary(principal.getName()));
    }
}
