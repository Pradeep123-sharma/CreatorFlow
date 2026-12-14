package com.autodm.filter;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import java.sql.Timestamp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class JdbcAuthRateLimitStoreTest {

    @Test
    void shouldAllowWithinLimitAndReturnRetryAfterWhenExceeded() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        JdbcAuthRateLimitStore store = new JdbcAuthRateLimitStore(jdbcTemplate);

        when(jdbcTemplate.query(anyString(), any(ResultSetExtractor.class), eq("/login|10.0.0.1")))
                .thenReturn(0L)
                .thenReturn(45L);

        long allowed = store.checkAndConsume("/login|10.0.0.1", 20, 60_000L, 1_700_000_000_000L);
        long limited = store.checkAndConsume("/login|10.0.0.1", 20, 60_000L, 1_700_000_015_000L);

        assertEquals(0L, allowed);
        assertEquals(45L, limited);
        verify(jdbcTemplate, times(2)).update(
                contains("INSERT INTO auth_rate_limits"),
                eq("/login|10.0.0.1"),
                anyLong(),
                any(Timestamp.class),
                anyLong(),
                eq(60_000L),
                eq(20),
                anyLong(),
                eq(60_000L),
                any(Timestamp.class),
                anyLong(),
                eq(60_000L),
                anyLong()
        );
        assertTrue(limited >= 1L);
    }
}
