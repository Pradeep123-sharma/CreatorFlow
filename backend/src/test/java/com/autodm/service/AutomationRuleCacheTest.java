package com.autodm.service;

import com.autodm.entity.AutomationDmCard;
import com.autodm.entity.AutomationKeyword;
import com.autodm.entity.AutomationPublicReply;
import com.autodm.entity.AutomationReplyVariant;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.AutomationRuleMedia;
import com.autodm.entity.DmCardButton;
import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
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
                .keywords(List.of(
                        AutomationKeyword.builder()
                                .id(10L)
                                .keyword("LINK")
                                .matchType(MatchType.EXACT)
                                .build(),
                        AutomationKeyword.builder()
                                .id(11L)
                                .keyword("PRICE")
                                .matchType(MatchType.CONTAINS)
                                .build()
                ))
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .id(20L)
                                .replyMessage("Here is the link!")
                                .weight(2)
                                .position(0)
                                .active(true)
                                .build()
                ))
                .publicReplies(List.of(
                        AutomationPublicReply.builder()
                                .id(25L)
                                .replyMessage("Sent you a DM!")
                                .position(0)
                                .active(true)
                                .build()
                ))
                .dmCard(AutomationDmCard.builder()
                        .id(30L)
                        .templateType(DmCardTemplateType.GENERIC)
                        .title("Guide Card")
                        .active(true)
                        .buttons(List.of(DmCardButton.builder()
                                .id(40L)
                                .buttonType(DmCardButtonType.WEB_URL)
                                .title("Open")
                                .url("https://example.com")
                                .position(0)
                                .build()))
                        .build())
                .targetMedia(List.of(
                        AutomationRuleMedia.builder().id(50L).mediaId("18000000000000001").build(),
                        AutomationRuleMedia.builder().id(51L).mediaId("18000000000000002").build()
                ))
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
        assertEquals(2, second.get(0).getKeywords().size());
        assertEquals("LINK", second.get(0).getKeywords().get(0).getKeyword());
        assertEquals(MatchType.CONTAINS, second.get(0).getKeywords().get(1).getMatchType());
        assertEquals(1, second.get(0).getReplyVariants().size());
        assertEquals("Here is the link!", second.get(0).getReplyVariants().get(0).getReplyMessage());
        assertEquals(2, second.get(0).getReplyVariants().get(0).getWeight());
        assertEquals(1, second.get(0).getPublicReplies().size());
        assertEquals("Sent you a DM!", second.get(0).getPublicReplies().get(0).getReplyMessage());
        assertNotNull(second.get(0).getDmCard());
        assertEquals("Guide Card", second.get(0).getDmCard().getTitle());
        assertEquals(1, second.get(0).getDmCard().getButtons().size());
        assertEquals(List.of("18000000000000001", "18000000000000002"), second.get(0).resolvedMediaIds());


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
