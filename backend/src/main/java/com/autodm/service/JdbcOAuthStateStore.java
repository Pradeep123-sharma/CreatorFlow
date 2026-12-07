package com.autodm.service;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

public class JdbcOAuthStateStore implements OAuthStateStore {

    private static final String INSERT_SQL = """
            INSERT INTO oauth_states (nonce, email, return_frontend_url, expires_at)
            VALUES (?, ?, ?, ?)
            """;

    private static final String SELECT_ACTIVE_SQL = """
            SELECT email, return_frontend_url, expires_at
            FROM oauth_states
            WHERE nonce = ?
              AND consumed_at IS NULL
              AND expires_at > ?
            """;

    private static final String CONSUME_SQL = """
            UPDATE oauth_states
            SET consumed_at = ?
            WHERE nonce = ?
              AND consumed_at IS NULL
              AND expires_at > ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcOAuthStateStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void save(String nonce, PendingOAuthState state) {
        jdbcTemplate.update(
                INSERT_SQL,
                nonce,
                state.email(),
                state.returnFrontendUrl(),
                Timestamp.from(state.expiry())
        );
    }

    @Override
    public Optional<PendingOAuthState> findActive(String nonce, Instant now) {
        Timestamp nowTimestamp = Timestamp.from(now);
        return jdbcTemplate.query(SELECT_ACTIVE_SQL, rs -> {
            if (!rs.next()) {
                return Optional.empty();
            }
            String email = rs.getString("email");
            String returnFrontendUrl = rs.getString("return_frontend_url");
            Timestamp expiresAt = rs.getTimestamp("expires_at");
            if (expiresAt == null) {
                return Optional.empty();
            }
            return Optional.of(new PendingOAuthState(email, returnFrontendUrl, expiresAt.toInstant()));
        }, nonce, nowTimestamp);
    }

    @Override
    public boolean markConsumed(String nonce, Instant now) {
        Timestamp nowTimestamp = Timestamp.from(now);
        int updated = jdbcTemplate.update(CONSUME_SQL, nowTimestamp, nonce, nowTimestamp);
        return updated == 1;
    }
}
