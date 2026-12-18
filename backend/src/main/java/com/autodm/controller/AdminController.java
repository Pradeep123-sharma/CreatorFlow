package com.autodm.controller;

import com.autodm.dto.*;
import com.autodm.entity.UserRole;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.service.AdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/overview")
    public ResponseEntity<AdminOverviewResponse> overview(Principal principal) {
        adminService.verifyActiveAdmin(principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.getOverview());
    }

    @GetMapping("/users")
    public ResponseEntity<AdminPageResponse<AdminUserResponse>> listUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) Boolean verified,
            @RequestParam(required = false) Boolean suspended,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal
    ) {
        adminService.verifyActiveAdmin(principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.listUsers(search, role, verified, suspended, page, size));
    }

    @PatchMapping("/users/{userId}/role")
    public ResponseEntity<AdminUserResponse> updateUserRole(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateRoleRequest request,
            Principal principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.updateUserRole(userId, request.role(), principal.getName()));
    }

    @PatchMapping("/users/{userId}/suspension")
    public ResponseEntity<AdminUserResponse> updateUserSuspension(
            @PathVariable Long userId,
            @Valid @RequestBody AdminUpdateSuspensionRequest request,
            Principal principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.updateUserSuspension(
                        userId,
                        request.suspended(),
                        request.reason(),
                        principal.getName()
                ));
    }

    @PostMapping("/users/{userId}/verify-email")
    public ResponseEntity<AdminUserResponse> verifyUserEmail(
            @PathVariable Long userId,
            Principal principal
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.verifyUserEmail(userId, principal.getName()));
    }

    @GetMapping("/instagram-accounts")
    public ResponseEntity<AdminPageResponse<AdminInstagramAccountResponse>> listInstagramAccounts(
            @RequestParam(required = false) String search,
            @RequestParam(required = false, defaultValue = "ALL") String health,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal
    ) {
        adminService.verifyActiveAdmin(principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.listInstagramAccounts(search, health, page, size));
    }

    @GetMapping("/deliveries")
    public ResponseEntity<AdminPageResponse<AdminDeliveryResponse>> listDeliveries(
            @RequestParam(required = false) MessageDeliveryStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal
    ) {
        adminService.verifyActiveAdmin(principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.listDeliveries(status, search, page, size));
    }

    @GetMapping("/webhooks")
    public ResponseEntity<AdminPageResponse<AdminWebhookEventResponse>> listWebhooks(
            @RequestParam(required = false) WebhookEventStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal
    ) {
        adminService.verifyActiveAdmin(principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.listWebhookEvents(status, search, page, size));
    }

    @PostMapping("/webhooks/{eventId}/retry")
    public ResponseEntity<Map<String, String>> retryWebhookEvent(
            @PathVariable Long eventId,
            Principal principal
    ) {
        adminService.retryFailedWebhookEvent(eventId, principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("message", "Webhook event queued for retry"));
    }

    @GetMapping("/compliance")
    public ResponseEntity<AdminPageResponse<AdminComplianceRequestResponse>> listComplianceRequests(
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal
    ) {
        adminService.verifyActiveAdmin(principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.listComplianceRequests(type, page, size));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<AdminPageResponse<AdminAuditLogResponse>> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal
    ) {
        adminService.verifyActiveAdmin(principal.getName());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(adminService.listAuditLogs(page, size));
    }
}
