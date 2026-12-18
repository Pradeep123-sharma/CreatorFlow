package com.autodm.controller;

import com.autodm.dto.CurrentSubscriptionResponse;
import com.autodm.dto.SubscriptionUsageResponse;
import com.autodm.service.SubscriptionReadService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/subscriptions/me")
@RequiredArgsConstructor
public class CurrentSubscriptionController {

    private final SubscriptionReadService subscriptionReadService;

    @GetMapping
    public ResponseEntity<CurrentSubscriptionResponse> getCurrentSubscription(Principal principal) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(subscriptionReadService.getCurrentSubscription(principal.getName()));
    }

    @GetMapping("/usage")
    public ResponseEntity<SubscriptionUsageResponse> getCurrentUsage(Principal principal) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(subscriptionReadService.getCurrentUsage(principal.getName()));
    }
}
