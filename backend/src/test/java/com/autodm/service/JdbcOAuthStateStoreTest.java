package com.autodm.service;

import com.autodm.service.OAuthStateStore.PendingOAuthState;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class JdbcOAuthStateStoreTest {

    @Test
    void shouldSaveFindAndAtomicallyConsumeOAuthState() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        JdbcOAuthStateStore store = new JdbcOAuthStateStore(jdbcTemplate);

        Instant now = Instant.ofEpochSecond(1_700_000_000L);
        Instant expiry = now.plusSeconds(600);
        PendingOAuthState pending = new PendingOAuthState("creator@example.com", "http://localhost:5173", expiry);

        store.save("nonce-123", pending);

        verify(jdbcTemplate).update(
                contains("INSERT INTO oauth_states"),
                eq("nonce-123"),
                eq("creator@example.com"),
                eq("http://localhost:5173"),
                eq(Timestamp.from(expiry))
        );

        when(jdbcTemplate.query(
                contains("SELECT email, return_frontend_url, expires_at"),
                any(ResultSetExtractor.class),
                eq("nonce-123"),
                eq(Timestamp.from(now))
        )).thenReturn(Optional.of(pending));

        Optional<PendingOAuthState> found = store.findActive("nonce-123", now);
        assertTrue(found.isPresent());
        assertEquals("creator@example.com", found.get().email());
        assertEquals("http://localhost:5173", found.get().returnFrontendUrl());

        when(jdbcTemplate.update(
                contains("UPDATE oauth_states"),
                eq(Timestamp.from(now)),
                eq("nonce-123"),
                eq(Timestamp.from(now))
        )).thenReturn(1).thenReturn(0);

        assertTrue(store.markConsumed("nonce-123", now));
        assertFalse(store.markConsumed("nonce-123", now));
    }
}
