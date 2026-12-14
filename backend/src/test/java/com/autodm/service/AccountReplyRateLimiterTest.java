package com.autodm.service;

import com.autodm.filter.InMemoryAuthRateLimitStore;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class AccountReplyRateLimiterTest {

    @Test
    void shouldEnforceRateLimitPerInstagramAccountAndResetOnNextWindow() {
        AtomicLong nowMillis = new AtomicLong(1_700_000_000_000L);
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("UTC");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return Instant.ofEpochMilli(nowMillis.get());
            }
        };

        var limiter = new AccountReplyRateLimiter(
                true,
                2,
                60,
                new InMemoryAuthRateLimitStore(100),
                clock
        );

        // Account A allowed twice, blocked on 3rd
        assertEquals(0L, limiter.checkAndConsume("17841400000000001"));
        assertEquals(0L, limiter.checkAndConsume("17841400000000001"));
        assertTrue(limiter.checkAndConsume("17841400000000001") > 0L);

        // Account B has its own independent bucket
        assertEquals(0L, limiter.checkAndConsume("17841400000000002"));

        // After 60 seconds window resets for Account A
        nowMillis.addAndGet(61_000L);
        assertEquals(0L, limiter.checkAndConsume("17841400000000001"));
    }

    @Test
    void shouldAllowAllWhenDisabled() {
        var limiter = AccountReplyRateLimiter.unlimited();
        assertEquals(0L, limiter.checkAndConsume("17841400000000001"));
        assertEquals(0L, limiter.checkAndConsume("17841400000000001"));
        assertEquals(0L, limiter.checkAndConsume("17841400000000001"));
    }
}
