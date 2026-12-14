package com.autodm.controller;

import com.autodm.service.MetaComplianceService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/meta")
public class MetaComplianceController {

    private final MetaComplianceService complianceService;
    private final String frontendUrl;

    @Autowired
    public MetaComplianceController(
            MetaComplianceService complianceService,
            @Value("${app.frontend-url:}") String frontendUrl
    ) {
        this.complianceService = complianceService;
        this.frontendUrl = normalizeBaseUrl(frontendUrl);
    }

    @PostMapping(value = "/deauthorize", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Map<String, Object>> deauthorize(
            @RequestParam(name = "signed_request", required = false) String signedRequest
    ) {
        try {
            var result = complianceService.handleDeauthorize(signedRequest);
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "success", true,
                            "confirmation_code", result.confirmationCode(),
                            "status", result.status()
                    ));
        } catch (IllegalArgumentException ex) {
            log.warn("Rejected Meta deauthorize callback: {}", ex.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "success", false,
                            "message", ex.getMessage()
                    ));
        }
    }

    @PostMapping(value = "/data-deletion", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Map<String, Object>> dataDeletion(
            @RequestParam(name = "signed_request", required = false) String signedRequest,
            HttpServletRequest request
    ) {
        try {
            var result = complianceService.handleDataDeletion(signedRequest);
            String statusUrl = buildDeletionStatusUrl(request, result.confirmationCode());
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "url", statusUrl,
                            "confirmation_code", result.confirmationCode()
                    ));
        } catch (IllegalArgumentException ex) {
            log.warn("Rejected Meta data deletion callback: {}", ex.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "success", false,
                            "message", ex.getMessage()
                    ));
        }
    }

    @GetMapping("/data-deletion/status")
    public ResponseEntity<Map<String, Object>> dataDeletionStatus(
            @RequestParam(name = "code", required = false) String code
    ) {
        if (code == null || code.isBlank()) {
            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of("message", "Confirmation code is required"));
        }

        return complianceService.getDataDeletionStatus(code)
                .<ResponseEntity<Map<String, Object>>>map(status -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .body(Map.of(
                                "confirmationCode", status.confirmationCode(),
                                "status", status.status(),
                                "accountsAffected", status.accountsAffected(),
                                "requestedAt", status.requestedAt() != null ? status.requestedAt().toString() : "",
                                "completedAt", status.completedAt() != null ? status.completedAt().toString() : ""
                        )))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .cacheControl(CacheControl.noStore())
                        .body(Map.of("message", "Deletion request not found")));
    }

    private String buildDeletionStatusUrl(HttpServletRequest request, String confirmationCode) {
        String baseUrl = !frontendUrl.isBlank() ? frontendUrl : extractRequestOrigin(request);
        if (baseUrl.isBlank()) {
            return "/data-deletion?code=" + confirmationCode;
        }
        return baseUrl + "/data-deletion?code=" + confirmationCode;
    }

    private static String extractRequestOrigin(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        if (scheme == null || scheme.isBlank() || host == null || host.isBlank()) {
            return "";
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        boolean isDefaultPort = ("http".equals(lowerScheme) && port == 80)
                || ("https".equals(lowerScheme) && port == 443)
                || port <= 0;
        return isDefaultPort ? lowerScheme + "://" + host : lowerScheme + "://" + host + ":" + port;
    }

    private static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.strip();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return "";
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
