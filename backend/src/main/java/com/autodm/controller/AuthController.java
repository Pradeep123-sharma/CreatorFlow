package com.autodm.controller;

import com.autodm.dto.EmailActionRequest;
import com.autodm.dto.RegisterRequest;
import com.autodm.dto.ResetPasswordRequest;
import com.autodm.dto.UserProfileResponse;
import com.autodm.dto.VerifyEmailRequest;
import com.autodm.entity.UserRole;
import com.autodm.repository.UserRepository;
import com.autodm.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.security.Principal;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserRepository userRepository;
    private final String frontendUrl;

    public AuthController(AuthService authService, UserRepository userRepository) {
        this(authService, userRepository, "");
    }

    @Autowired
    public AuthController(
            AuthService authService,
            UserRepository userRepository,
            @Value("${app.frontend-url:}") String frontendUrl
    ) {
        this.authService = authService;
        this.userRepository = userRepository;
        this.frontendUrl = normalizeFrontendUrl(frontendUrl);
    }

    @GetMapping("/csrf")
    public ResponseEntity<CsrfToken> csrf(CsrfToken token) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(token);
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> me(Principal principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        var user = userRepository.findByEmail(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        String role = user.getRole() != null ? user.getRole().name() : UserRole.USER.name();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new UserProfileResponse(
                        user.getId(),
                        user.getEmail(),
                        user.isEmailVerified(),
                        role,
                        user.getCreatedAt()
                ));
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest) {

        String origin = resolveSafeFrontendOrigin(httpRequest);
        AuthService.RegisterResult result = authService.register(request, origin);

        String message;
        if (!result.verificationRequired()) {
            message = "User registered successfully";
        } else if (result.emailSent()) {
            message = "Account created. Please check your email to verify your account.";
        } else {
            message = "Account created, but we could not send the verification email yet. Please request a new verification link.";
        }

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message", message,
                        "verificationRequired", result.verificationRequired(),
                        "emailSent", result.emailSent()
                ));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, Object>> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request) {

        AuthService.VerifyEmailResult result = authService.verifyEmail(request.token());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message", result.message(),
                        "verified", result.verified()
                ));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String, String>> resendVerification(
            @Valid @RequestBody EmailActionRequest request,
            HttpServletRequest httpRequest) {

        authService.resendVerificationEmail(request.email(), resolveSafeFrontendOrigin(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message",
                        "If an unverified account exists for that email, a verification link has been sent."
                ));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody EmailActionRequest request,
            HttpServletRequest httpRequest) {

        authService.requestPasswordReset(request.email(), resolveSafeFrontendOrigin(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message",
                        "If an account exists for that email, a password reset link has been sent."
                ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {

        authService.resetPassword(request.token(), request.password());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                        "message",
                        "Password reset successfully. You can now log in."
                ));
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
        if (isTrustedOrigin(originHeader, requestOrigin)) {
            return originHeader;
        }

        String refererOrigin = extractOrigin(request.getHeader(HttpHeaders.REFERER));
        if (isTrustedOrigin(refererOrigin, requestOrigin)) {
            return refererOrigin;
        }

        return requestOrigin != null ? requestOrigin : "";
    }

    private static boolean isTrustedOrigin(String candidateOrigin, String requestOrigin) {
        if (candidateOrigin == null || candidateOrigin.isBlank()) {
            return false;
        }
        if (requestOrigin != null && requestOrigin.equalsIgnoreCase(candidateOrigin)) {
            return true;
        }
        URI uri = parseOriginUri(candidateOrigin);
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if ("localhost".equals(host) || "127.0.0.1".equals(host) || "[::1]".equals(host)) {
            return "http".equals(scheme) || "https".equals(scheme);
        }
        return "https".equals(scheme) && (
                isSubdomainOf(host, ".ngrok-free.dev")
                        || isSubdomainOf(host, ".ngrok-free.app")
                        || isSubdomainOf(host, ".ngrok.io")
        );
    }

    private static boolean isSubdomainOf(String host, String suffix) {
        return host.endsWith(suffix) && host.length() > suffix.length();
    }

    private static String extractRequestOrigin(HttpServletRequest request) {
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
