package com.autodm.service;

import com.autodm.entity.AutomationRule;
import com.autodm.enums.MatchType;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class AutomationRuleCacheTest {

    @Test
    void shouldCacheRulesUntilTtlExpiresOrEvicted() {
        AtomicLong nowMillis = new AtomicLong(1_700_000_000_000L);
        Clock clock = fixedMutableClock(nowMillis);
        AutomationRuleCache cache = new AutomationRuleCache(30, 100, clock);

        AtomicInteger loaderCalls = new AtomicInteger(0);
        AutomationRule rule = AutomationRule.builder()
                .id(1L)
                .keyword("LINK")
                .matchType(MatchType.EXACT)
                .replyMessage("Here is the link!")
                .active(true)
                .priority(10)
                .createdAt(Instant.now(clock))
                .build();

        var first = cache.getOrLoad(5L, () -> {
            loaderCalls.incrementAndGet();
            return List.of(rule);
        });
        var second = cache.getOrLoad(5L, () -> {
            loaderCalls.incrementAndGet();
            return List.of(rule);
        });

        assertEquals(1, loaderCalls.get());
        assertEquals(1, first.size());
        assertEquals(1, second.size());


        nowMillis.addAndGet(31_000L);
        cache.getOrLoad(5L, () -> {
            loaderCalls.incrementAndGet();
            return List.of(rule);
        });
        assertEquals(2, loaderCalls.get());


        cache.evict(5L);
        cache.getOrLoad(5L, () -> {
            loaderCalls.incrementAndGet();
            return List.of(rule);
        });
        assertEquals(3, loaderCalls.get());
    }

    @Test
    void shouldBypassCacheWhenTtlIsZero() {
        AutomationRuleCache cache = new AutomationRuleCache(0, 100, Clock.systemUTC());
        AtomicInteger loaderCalls = new AtomicInteger(0);

        cache.getOrLoad(5L, () -> {
            loaderCalls.incrementAndGet();
            return List.of();
        });
        cache.getOrLoad(5L, () -> {
            loaderCalls.incrementAndGet();
            return List.of();
        });

        assertEquals(2, loaderCalls.get());
    }

    private static Clock fixedMutableClock(AtomicLong millis) {
        return new Clock() {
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
                return Instant.ofEpochMilli(millis.get());
            }

            @Override
            public long millis() {
                return millis.get();
            }
        };
    }
}
