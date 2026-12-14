package com.autodm.controller;

import com.autodm.dto.MessageDeliveryResponse;
import com.autodm.dto.PagedResponse;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.service.DashboardDeliveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/deliveries")
@RequiredArgsConstructor
public class MessageDeliveryController {

    private final DashboardDeliveryService dashboardDeliveryService;

    @GetMapping
    public ResponseEntity<PagedResponse<MessageDeliveryResponse>> listDeliveries(
            Principal principal,
            @RequestParam(required = false) MessageDeliveryStatus status,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(dashboardDeliveryService.getDeliveryHistory(
                        principal.getName(),
                        status,
                        accountId,
                        search,
                        page,
                        size
                ));
    }
}
