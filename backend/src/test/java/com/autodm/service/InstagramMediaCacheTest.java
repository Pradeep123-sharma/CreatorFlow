package com.autodm.service;

import com.autodm.dto.MetaMediaListResponse;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class InstagramMediaCacheTest {

    @Test
    void shouldCacheMediaPagesUntilTtlExpiresOrEvicted() {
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

        InstagramMediaCache cache = new InstagramMediaCache(60, 100, clock);
        AtomicInteger calls = new AtomicInteger(0);

        var page = new MetaMediaListResponse(List.of(), null);

        cache.getOrLoad(10L, "media", 50, null, null, () -> {
            calls.incrementAndGet();
            return page;
        });
        cache.getOrLoad(10L, "media", 50, null, null, () -> {
            calls.incrementAndGet();
            return page;
        });
        assertEquals(1, calls.get());

        nowMillis.addAndGet(61_000L);
        cache.getOrLoad(10L, "media", 50, null, null, () -> {
            calls.incrementAndGet();
            return page;
        });
        assertEquals(2, calls.get());

        cache.evictAccount(10L);
        cache.getOrLoad(10L, "media", 50, null, null, () -> {
            calls.incrementAndGet();
            return page;
        });
        assertEquals(3, calls.get());
    }
}
