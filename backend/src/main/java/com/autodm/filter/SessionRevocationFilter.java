package com.autodm.filter;

import com.autodm.service.CustomUserDetailsService.SessionUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

@RequiredArgsConstructor
public class SessionRevocationFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SessionUser user) {
            boolean current = Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS(SELECT 1 FROM users
                        WHERE id = ? AND session_version = ? AND suspended = false AND deleted = false AND role = ?)
                    """, Boolean.class, user.id(), user.version(),
                    user.getAuthorities().iterator().next().getAuthority().substring("ROLE_".length())));

            HttpSession httpSession = request.getSession(false);
            String sessionHash = httpSession != null ? sha256Hex(httpSession.getId()) : null;
            if (current && sessionHash != null) {
                List<Timestamp> revoked = jdbc.query(
                        "SELECT revoked_at FROM user_sessions WHERE session_id_hash = ? AND user_id = ?",
                        (rs, rowNum) -> rs.getTimestamp("revoked_at"),
                        sessionHash,
                        user.id()
                );
                if (!revoked.isEmpty() && revoked.get(0) != null) {
                    current = false;
                } else if (revoked.isEmpty()) {
                    Instant now = Instant.now();
                    Timestamp ts = Timestamp.from(now);
                    String userAgent = truncate(request.getHeader("User-Agent"), 255);
                    String ipAddress = truncate(request.getRemoteAddr(), 64);
                    jdbc.update(
                            """
                            INSERT INTO user_sessions (user_id, session_id_hash, session_version, user_agent, ip_address, created_at, last_active_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            ON DUPLICATE KEY UPDATE last_active_at = VALUES(last_active_at)
                            """,
                            user.id(),
                            sessionHash,
                            user.version(),
                            userAgent,
                            ipAddress,
                            ts,
                            ts
                    );
                } else {
                    jdbc.update(
                            "UPDATE user_sessions SET last_active_at = ? WHERE session_id_hash = ? AND last_active_at < ?",
                            Timestamp.from(Instant.now()),
                            sessionHash,
                            Timestamp.from(Instant.now().minusSeconds(60))
                    );
                }
            }

            if (!current) {
                new SecurityContextLogoutHandler().logout(request, response, authentication);
                if (request.getServletPath().startsWith("/api/admin/")
                        || request.getRequestURI().startsWith(request.getContextPath() + "/api/admin/")) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"Access denied\"}");
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    public static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
