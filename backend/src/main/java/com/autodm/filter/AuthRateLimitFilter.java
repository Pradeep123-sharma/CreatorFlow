package com.autodm.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.Set;


public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> RATE_LIMITED_PATHS = Set.of(
            "/login",
            "/api/auth/register",
            "/api/auth/verify-email",
            "/api/auth/resend-verification",
            "/api/auth/forgot-password",
            "/api/auth/reset-password",
            "/api/account/email/change",
            "/api/account/email/confirm",
            "/api/account/password",
            "/api/account/sessions/logout-all",
            "/api/account/delete",
            "/api/contact"
    );
    private static final int DEFAULT_MAX_BUCKETS = 50_000;

    private final boolean enabled;
    private final int maxRequests;
    private final long windowMillis;
    private final Clock clock;
    private final AuthRateLimitStore store;

    public AuthRateLimitFilter(boolean enabled, int maxRequests, int windowSeconds) {
        this(enabled, maxRequests, windowSeconds, DEFAULT_MAX_BUCKETS, Clock.systemUTC());
    }

    public AuthRateLimitFilter(
            boolean enabled,
            int maxRequests,
            int windowSeconds,
            AuthRateLimitStore store
    ) {
        this(enabled, maxRequests, windowSeconds, store, Clock.systemUTC());
    }

    AuthRateLimitFilter(
            boolean enabled,
            int maxRequests,
            int windowSeconds,
            int maxBuckets,
            Clock clock
    ) {
        this(enabled, maxRequests, windowSeconds, new InMemoryAuthRateLimitStore(maxBuckets), clock);
    }

    AuthRateLimitFilter(
            boolean enabled,
            int maxRequests,
            int windowSeconds,
            AuthRateLimitStore store,
            Clock clock
    ) {
        if (maxRequests <= 0 || windowSeconds <= 0 || store == null || clock == null) {
            throw new IllegalArgumentException("Rate limit parameters must be positive");
        }
        this.enabled = enabled;
        this.maxRequests = maxRequests;
        this.windowMillis = windowSeconds * 1000L;
        this.store = store;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled || !"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = resolveApplicationPath(request);
        return !RATE_LIMITED_PATHS.contains(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String remoteAddr = request.getRemoteAddr();
        String clientIp = (remoteAddr == null || remoteAddr.isBlank()) ? "unknown" : remoteAddr;
        String key = resolveApplicationPath(request) + "|" + clientIp;

        long nowMillis = clock.millis();
        long retryAfterSeconds = store.checkAndConsume(key, maxRequests, windowMillis, nowMillis);
        if (retryAfterSeconds > 0) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
            response.getWriter().write("{\"message\":\"Too many requests. Please try again later.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static String resolveApplicationPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath != null && !servletPath.isEmpty()) {
            return servletPath;
        }
        String requestUri = request.getRequestURI();
        if (requestUri == null) {
            return "";
        }
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && requestUri.startsWith(contextPath)) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }
}
