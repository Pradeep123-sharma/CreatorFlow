package com.autodm.controller;

import com.autodm.dto.ActiveSessionResponse;
import com.autodm.dto.ChangeEmailRequest;
import com.autodm.dto.ChangePasswordRequest;
import com.autodm.dto.ConfirmEmailChangeRequest;
import com.autodm.dto.DeleteAccountRequest;
import com.autodm.dto.UpdateProfileRequest;
import com.autodm.dto.UserProfileResponse;
import com.autodm.service.AccountSettingsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/account")
public class AccountSettingsController {

    private final AccountSettingsService accountSettingsService;
    private final String frontendUrl;

    public AccountSettingsController(
            AccountSettingsService accountSettingsService,
            @Value("${app.frontend-url:}") String frontendUrl
    ) {
        this.accountSettingsService = accountSettingsService;
        this.frontendUrl = normalizeFrontendUrl(frontendUrl);
    }

    @GetMapping("/profile")
    public ResponseEntity<UserProfileResponse> getProfile(Principal principal) {
        String email = requirePrincipalEmail(principal);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accountSettingsService.getProfile(email));
    }

    @PutMapping("/profile")
    public ResponseEntity<UserProfileResponse> updateProfile(
            Principal principal,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        String email = requirePrincipalEmail(principal);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accountSettingsService.updateProfile(email, request));
    }

    @PostMapping("/email/change")
    public ResponseEntity<Map<String, String>> requestEmailChange(
            Principal principal,
            @Valid @RequestBody ChangeEmailRequest request,
            HttpServletRequest httpRequest
    ) {
        String email = requirePrincipalEmail(principal);
        accountSettingsService.requestEmailChange(email, request, resolveSafeFrontendOrigin(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message",
                        "Verification link sent to your new email address. Confirm it to complete the change."
                ));
    }

    @PostMapping("/email/confirm")
    public ResponseEntity<Map<String, Object>> confirmEmailChange(
            @Valid @RequestBody ConfirmEmailChangeRequest request
    ) {
        accountSettingsService.confirmEmailChange(request.token());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "verified", true,
                        "message", "Your email address has been updated. Please log in with your new email."
                ));
    }

    @PostMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(
            Principal principal,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        String email = requirePrincipalEmail(principal);
        accountSettingsService.changePassword(email, request, httpRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message",
                        "Password updated. For your security, all sessions have been signed out. Please log in again."
                ));
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<ActiveSessionResponse>> listSessions(
            Principal principal,
            HttpServletRequest httpRequest
    ) {
        String email = requirePrincipalEmail(principal);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accountSettingsService.listActiveSessions(email, httpRequest));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Map<String, String>> revokeSession(
            Principal principal,
            @PathVariable Long sessionId,
            HttpServletRequest httpRequest
    ) {
        String email = requirePrincipalEmail(principal);
        accountSettingsService.revokeSession(email, sessionId, httpRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("message", "Session revoked."));
    }

    @PostMapping("/sessions/logout-all")
    public ResponseEntity<Map<String, String>> logoutAllDevices(
            Principal principal,
            HttpServletRequest httpRequest
    ) {
        String email = requirePrincipalEmail(principal);
        accountSettingsService.logoutAllDevices(email, httpRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("message", "Signed out from all devices."));
    }

    @PostMapping("/delete")
    public ResponseEntity<Map<String, String>> deleteAccount(
            Principal principal,
            @Valid @RequestBody DeleteAccountRequest request,
            HttpServletRequest httpRequest
    ) {
        String email = requirePrincipalEmail(principal);
        accountSettingsService.deleteAccount(email, request, httpRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("message", "Your account has been permanently deleted."));
    }

    private static String requirePrincipalEmail(Principal principal) {
        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return principal.getName();
    }

    private String resolveSafeFrontendOrigin(HttpServletRequest request) {
        if (!frontendUrl.isBlank()) {
            return frontendUrl;
        }
        if (request == null) {
            return "";
        }
        String requestOrigin = extractRequestOrigin(request);
        String originHeader = extractOrigin(request.getHeader(HttpHeaders.ORIGIN));
        if (originHeader != null && requestOrigin != null && requestOrigin.equalsIgnoreCase(originHeader)) {
            return originHeader;
        }
        return requestOrigin != null ? requestOrigin : "";
    }

    private static String extractRequestOrigin(HttpServletRequest request) {
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        if (scheme == null || host == null) {
            return null;
        }
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443)
                || port <= 0;
        return defaultPort
                ? scheme.toLowerCase(Locale.ROOT) + "://" + host
                : scheme.toLowerCase(Locale.ROOT) + "://" + host + ":" + port;
    }

    private static String extractOrigin(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(rawUrl.strip());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            return uri.getPort() > 0
                    ? uri.getScheme().toLowerCase(Locale.ROOT) + "://" + uri.getHost() + ":" + uri.getPort()
                    : uri.getScheme().toLowerCase(Locale.ROOT) + "://" + uri.getHost();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String normalizeFrontendUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.strip();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
