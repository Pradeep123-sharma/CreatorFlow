package com.autodm.controller;

import com.autodm.dto.InstagramAccountResponse;
import com.autodm.dto.InstagramProfileResponse;
import com.autodm.dto.InstagramStatusResponse;
import com.autodm.dto.ShortLivedTokenResponse;
import com.autodm.service.InstagramAccountService;
import com.autodm.service.InstagramOAuthService;
import com.autodm.service.MonthlyDmUsageService;
import com.autodm.service.OAuthStateService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/instagram")
public class InstagramController {

    private final InstagramAccountService accountService;
    private final InstagramOAuthService oauthService;
    private final OAuthStateService stateService;
    private final MonthlyDmUsageService monthlyDmUsageService;
    private final String frontendUrl;

    public InstagramController(
            InstagramAccountService accountService,
            InstagramOAuthService oauthService,
            OAuthStateService stateService
    ) {
        this(accountService, oauthService, stateService, null, "");
    }

    public InstagramController(
            InstagramAccountService accountService,
            InstagramOAuthService oauthService,
            OAuthStateService stateService,
            String frontendUrl
    ) {
        this(accountService, oauthService, stateService, null, frontendUrl);
    }

    @Autowired
    public InstagramController(
            InstagramAccountService accountService,
            InstagramOAuthService oauthService,
            OAuthStateService stateService,
            MonthlyDmUsageService monthlyDmUsageService,
            @Value("${app.frontend-url:}") String frontendUrl
    ) {
        this.accountService = accountService;
        this.oauthService = oauthService;
        this.stateService = stateService;
        this.monthlyDmUsageService = monthlyDmUsageService;
        this.frontendUrl = normalizeFrontendUrl(frontendUrl);
    }

    @GetMapping("/status")
    public ResponseEntity<InstagramStatusResponse> status(Principal principal) {
        Instant now = Instant.now();

        var rawAccounts = accountService.getAccounts(principal.getName());
        Map<Long, Long> monthlyCounts = Map.of();
        if (monthlyDmUsageService != null && !rawAccounts.isEmpty()) {
            Long userId = rawAccounts.get(0).getUser() != null ? rawAccounts.get(0).getUser().getId() : null;
            if (userId != null) {
                monthlyCounts = monthlyDmUsageService.getSentCountMapForUser(userId);
            }
        }
        Map<Long, Long> countsSnapshot = monthlyCounts;

        var accounts = rawAccounts
                .stream()
                .map(account -> new InstagramAccountResponse(
                        account.getId(),
                        account.getIgUserId(),
                        account.getUsername(),
                        account.getTokenExpiresAt(),
                        account.getTokenExpiresAt() != null && !account.getTokenExpiresAt().isAfter(now),
                        countsSnapshot.getOrDefault(account.getId(), 0L)
                ))
                .toList();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new InstagramStatusResponse(!accounts.isEmpty(), accounts));
    }

    @GetMapping("/verify")
    public ResponseEntity<Map<String, Object>> verify(
            @RequestParam String igUserId,
            Principal principal) {
        try {
            var result = accountService.verifyAccountDetailed(principal.getName(), igUserId);
            String message;
            if (!result.verified()) {
                message = "Account verification unsuccessful";
            } else if (!result.webhookSubscribed()) {
                String reason = (result.webhookError() != null && !result.webhookError().isBlank())
                        ? " (" + result.webhookError() + ")"
                        : "";
                message = "Instagram account verified, but comment webhook subscription failed"
                        + reason
                        + ". Check Meta App Webhooks callback URL and permissions.";
            } else {
                message = "Instagram account and comment webhook subscription verified successfully";
            }

            Map<String, Object> body = new HashMap<>();
            body.put("verified", result.verified());
            body.put("webhookSubscribed", result.webhookSubscribed());
            body.put("igUserId", igUserId);
            body.put("message", message);

            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(body);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "verified", false,
                            "webhookSubscribed", false,
                            "message", "Instagram account not found"
                    ));
        } catch (RestClientException ex) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "verified", false,
                            "webhookSubscribed", false,
                            "message", "Meta API verification failed"
                    ));
        } catch (RuntimeException ex) {
            return ResponseEntity.internalServerError()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                            "verified", false,
                            "webhookSubscribed", false,
                            "message", "Unable to verify Instagram account"
                    ));
        }
    }

    @DeleteMapping("/disconnect")
    public ResponseEntity<Map<String, String>> disconnect(
            @RequestParam(required = false) Long accountId,
            Principal principal) {
        try {
            if (accountId == null) {
                accountService.disconnect(principal.getName());
                return ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .body(Map.of("message", "Instagram disconnected successfully"));
            }

            accountService.disconnect(principal.getName(), accountId);
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of("message", "Instagram account disconnected successfully"));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of("message", "Instagram account not found"));
        }
    }

    @DeleteMapping("/accounts/{accountId}")
    public ResponseEntity<Map<String, String>> disconnectAccount(
            @PathVariable Long accountId,
            Principal principal) {
        return disconnect(accountId, principal);
    }

    @GetMapping("/connect")
    public ResponseEntity<Void> connect(
            @RequestParam(required = false) String frontendOrigin,
            Principal principal,
            HttpSession session,
            HttpServletRequest request) {
        String returnFrontendUrl = resolveSafeReturnFrontendUrl(request, frontendOrigin);
        String state = stateService.generateState(session, principal.getName(), returnFrontendUrl);
        String authorizationUrl = oauthService.buildAuthorizationUrl(state);

        return ResponseEntity
                .status(HttpStatus.FOUND)
                .location(URI.create(authorizationUrl))
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @GetMapping("/oauth/callback")
    public ResponseEntity<Map<String, Object>> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            Principal principal,
            HttpServletRequest request) {

        boolean browserRedirect = prefersHtml(request);
        HttpSession session = request.getSession(false);
        String authenticatedEmail = principal != null ? principal.getName() : null;

        var resolutionOpt = (state == null || state.isBlank())
                ? java.util.Optional.<OAuthStateService.OAuthStateResolution>empty()
                : stateService.validateAndResolveState(session, state, authenticatedEmail);

        if (resolutionOpt.isEmpty()) {
            return callbackError(
                    browserRedirect,
                    HttpStatus.BAD_REQUEST,
                    "invalid_state",
                    "Invalid or expired OAuth state",
                    this.frontendUrl
            );
        }

        OAuthStateService.OAuthStateResolution resolution = resolutionOpt.get();
        String resolvedEmail = resolution.email();
        String targetFrontendUrl = (resolution.returnFrontendUrl() != null && !resolution.returnFrontendUrl().isBlank())
                ? resolution.returnFrontendUrl()
                : this.frontendUrl;

        if (error != null || code == null || code.isBlank()) {
            String reason = "access_denied".equals(error) ? "cancelled" : "authorization_failed";
            return callbackError(
                    browserRedirect,
                    HttpStatus.BAD_REQUEST,
                    reason,
                    "Instagram authorization failed",
                    targetFrontendUrl
            );
        }

        try {

            ShortLivedTokenResponse token = oauthService.exchangeCodeForToken(code);
            String accessToken = token.accessToken();


            Instant expiresAt = null;
            if (token.expiresIn() != null && token.expiresIn() > 0) {
                expiresAt = Instant.now().plusSeconds(token.expiresIn());
            }


            List<InstagramProfileResponse> profiles = oauthService.fetchInstagramAccounts(accessToken);

            if (profiles == null || profiles.isEmpty()) {
                throw new IllegalStateException("No assigned Instagram accounts found");
            }

            for (InstagramProfileResponse profile : profiles) {
                if (profile.userId() == null || profile.userId().isBlank()
                        || profile.username() == null || profile.username().isBlank()) {
                    throw new IllegalStateException("Invalid Instagram profile");
                }
            }


            java.util.Optional<String> metaUserId = oauthService.fetchMetaUserId(accessToken);

            for (InstagramProfileResponse profile : profiles) {
                if (metaUserId != null && metaUserId.isPresent()) {
                    accountService.saveAccount(
                            resolvedEmail,
                            profile.userId(),
                            metaUserId.get(),
                            profile.username(),
                            accessToken,
                            expiresAt
                    );
                } else {
                    accountService.saveAccount(
                            resolvedEmail,
                            profile.userId(),
                            profile.username(),
                            accessToken,
                            expiresAt
                    );
                }
                oauthService.subscribeToCommentWebhooks(profile.userId(), accessToken);
            }

            InstagramProfileResponse primaryProfile = profiles.get(0);
            String usernamesJoined = profiles.stream()
                    .map(InstagramProfileResponse::username)
                    .collect(java.util.stream.Collectors.joining(","));

            if (browserRedirect) {
                UriComponentsBuilder targetBuilder = UriComponentsBuilder
                        .fromUriString(targetFrontendUrl + "/instagram")
                        .queryParam("oauth", "success")
                        .queryParam("username", usernamesJoined);
                if (profiles.size() > 1) {
                    targetBuilder.queryParam("count", profiles.size());
                }
                URI target = targetBuilder
                        .build()
                        .encode()
                        .toUri();
                return ResponseEntity.<Map<String, Object>>status(HttpStatus.FOUND)
                        .location(target)
                        .cacheControl(CacheControl.noStore())
                        .build();
            }

            Map<String, Object> response = new HashMap<>();
            response.put("connected", true);
            response.put("message", profiles.size() == 1
                    ? "Instagram connected successfully"
                    : profiles.size() + " Instagram accounts connected successfully");
            response.put("igUserId", primaryProfile.userId());
            response.put("username", primaryProfile.username());
            response.put("tokenExpiresAt", expiresAt);
            if (profiles.size() > 1) {
                response.put("count", profiles.size());
                response.put("accounts", profiles.stream()
                        .map(p -> Map.of("igUserId", p.userId(), "username", p.username()))
                        .toList());
            }

            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(response);

        } catch (RestClientResponseException ex) {
            log.warn("Meta OAuth API request failed for user={} status={}",
                    resolvedEmail, ex.getStatusCode());
            return callbackError(
                    browserRedirect,
                    HttpStatus.BAD_GATEWAY,
                    "meta_api_error",
                    "Meta rejected the authorization request",
                    targetFrontendUrl
            );
        } catch (IllegalStateException ex) {
            if ("Instagram account already connected to another user".equals(ex.getMessage())) {
                log.warn("Instagram account conflict for user={}", resolvedEmail);
                return callbackError(
                        browserRedirect,
                        HttpStatus.CONFLICT,
                        "account_conflict",
                        "Instagram account already connected to another user",
                        targetFrontendUrl
                );
            }
            if ("No assigned Instagram accounts found".equals(ex.getMessage())) {
                log.warn("No assigned Instagram accounts found during OAuth for user={}", resolvedEmail);
                return callbackError(
                        browserRedirect,
                        HttpStatus.BAD_REQUEST,
                        "no_accounts_found",
                        "No Instagram Business or Creator account was returned by Meta for this login",
                        targetFrontendUrl
                );
            }
            log.error("Instagram OAuth callback failed for user={}: {}", resolvedEmail, ex.getClass().getSimpleName());
            return callbackError(
                    browserRedirect,
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "connection_failed",
                    "Instagram connection failed",
                    targetFrontendUrl
            );
        } catch (ResponseStatusException ex) {
            HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
            if (status == null) {
                status = HttpStatus.FORBIDDEN;
            }
            String message = (ex.getReason() != null && !ex.getReason().isBlank())
                    ? ex.getReason()
                    : "Plan limit reached for connecting Instagram accounts";
            log.warn("Instagram OAuth callback blocked for user={}: {}", resolvedEmail, message);
            return callbackError(
                    browserRedirect,
                    status,
                    "plan_limit_reached",
                    message,
                    targetFrontendUrl
            );
        } catch (RuntimeException ex) {
            log.error("Unexpected Instagram OAuth error for user={}: {}", resolvedEmail, ex.getClass().getSimpleName());
            return callbackError(
                    browserRedirect,
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "connection_failed",
                    "Instagram connection failed",
                    targetFrontendUrl
            );
        }
    }

    private ResponseEntity<Map<String, Object>> callbackError(
            boolean browserRedirect,
            HttpStatus status,
            String reason,
            String message,
            String targetFrontendUrl
    ) {
        if (browserRedirect) {
            String baseUrl = targetFrontendUrl == null ? "" : targetFrontendUrl;
            URI target = UriComponentsBuilder
                    .fromUriString(baseUrl + "/instagram")
                    .queryParam("oauth", "error")
                    .queryParam("reason", reason)
                    .build()
                    .encode()
                    .toUri();
            return ResponseEntity.<Map<String, Object>>status(HttpStatus.FOUND)
                    .location(target)
                    .cacheControl(CacheControl.noStore())
                    .build();
        }

        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "connected", false,
                        "message", message
                ));
    }

    private String resolveSafeReturnFrontendUrl(HttpServletRequest request, String frontendOriginParam) {
        String requestOrigin = extractRequestOrigin(request);
        String refererOrigin = extractOrigin(request.getHeader(HttpHeaders.REFERER));
        String originHeader = extractOrigin(request.getHeader(HttpHeaders.ORIGIN));
        String paramOrigin = extractOrigin(frontendOriginParam);

        if (refererOrigin != null) {
            if (isTrustedFrontendOrigin(refererOrigin, requestOrigin)) {
                return refererOrigin;
            }
        } else if (originHeader != null) {
            if (isTrustedFrontendOrigin(originHeader, requestOrigin)) {
                return originHeader;
            }
        } else if (paramOrigin != null && isTrustedFrontendOrigin(paramOrigin, requestOrigin)) {
            return paramOrigin;
        }

        if (!this.frontendUrl.isBlank()) {
            return this.frontendUrl;
        }
        return requestOrigin != null ? requestOrigin : "";
    }

    private boolean isTrustedFrontendOrigin(String candidateOrigin, String requestOrigin) {
        if (candidateOrigin == null || candidateOrigin.isBlank()) {
            return false;
        }
        if (!this.frontendUrl.isBlank() && this.frontendUrl.equalsIgnoreCase(candidateOrigin)) {
            return true;
        }
        if (requestOrigin != null && requestOrigin.equalsIgnoreCase(candidateOrigin)) {
            return true;
        }

        URI uri = parseOriginUri(candidateOrigin);
        if (uri == null) {
            return false;
        }

        boolean allowDevOrigins = this.frontendUrl.isBlank() || isLocalOrNgrokOrigin(this.frontendUrl);
        return allowDevOrigins && isLocalOrNgrokOrigin(candidateOrigin);
    }

    private static boolean isLocalOrNgrokOrigin(String origin) {
        URI uri = parseOriginUri(origin);
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost().toLowerCase(Locale.ROOT);

        if ("localhost".equals(host) || "127.0.0.1".equals(host) || "[::1]".equals(host)) {
            return "http".equals(scheme) || "https".equals(scheme);
        }

        if ("https".equals(scheme) && (isSubdomainOf(host, ".ngrok-free.dev") || isSubdomainOf(host, ".ngrok.io"))) {
            return true;
        }
        return false;
    }

    private static boolean isSubdomainOf(String host, String suffix) {
        return host.endsWith(suffix) && host.length() > suffix.length();
    }

    private static String extractRequestOrigin(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        if (scheme == null || scheme.isBlank() || host == null || host.isBlank()) {
            return null;
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        boolean isDefaultPort = ("http".equals(lowerScheme) && port == 80)
                || ("https".equals(lowerScheme) && port == 443)
                || port <= 0;
        return isDefaultPort ? lowerScheme + "://" + host : lowerScheme + "://" + host + ":" + port;
    }

    private static String extractOrigin(String rawUrl) {
        URI uri = parseOriginUri(rawUrl);
        if (uri == null) {
            return null;
        }
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        int port = uri.getPort();
        return port > 0 ? scheme + "://" + host + ":" + port : scheme + "://" + host;
    }

    private static URI parseOriginUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(rawUrl.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || uri.getRawUserInfo() != null) {
                return null;
            }
            String lowerScheme = scheme.toLowerCase(Locale.ROOT);
            if (!"http".equals(lowerScheme) && !"https".equals(lowerScheme)) {
                return null;
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static boolean prefersHtml(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains("text/html");
    }

    private static String normalizeFrontendUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return "";
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
