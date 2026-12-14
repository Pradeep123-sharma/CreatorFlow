package com.autodm.filter;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;


public class JdbcAuthRateLimitStore implements AuthRateLimitStore {

    private static final String UPSERT_SQL = """
            INSERT INTO auth_rate_limits (bucket_key, window_start_ms, request_count, expires_at)
            VALUES (?, ?, 1, ?)
            ON DUPLICATE KEY UPDATE
                request_count = IF(? - window_start_ms >= ?, 1, IF(request_count > ?, request_count, request_count + 1)),
                expires_at = IF(? - window_start_ms >= ?, ?, expires_at),
                window_start_ms = IF(? - window_start_ms >= ?, ?, window_start_ms)
            """;

    private static final String SELECT_SQL = """
            SELECT window_start_ms, request_count
            FROM auth_rate_limits
            WHERE bucket_key = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcAuthRateLimitStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public long checkAndConsume(String key, int maxRequests, long windowMillis, long nowMillis) {
        Timestamp expiresAt = Timestamp.from(Instant.ofEpochMilli(nowMillis + windowMillis));

        jdbcTemplate.update(
                UPSERT_SQL,
                key, nowMillis, expiresAt,
                nowMillis, windowMillis, maxRequests,
                nowMillis, windowMillis, expiresAt,
                nowMillis, windowMillis, nowMillis
        );

        return jdbcTemplate.query(SELECT_SQL, rs -> {
            if (!rs.next()) {
                return 0L;
            }
            long windowStartMs = rs.getLong("window_start_ms");
            int requestCount = rs.getInt("request_count");
            if (requestCount <= maxRequests) {
                return 0L;
            }
            long remainingMillis = windowMillis - (nowMillis - windowStartMs);
            return Math.max(1L, (remainingMillis + 999L) / 1000L);
        }, key);
    }
}
