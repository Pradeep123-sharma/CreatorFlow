package com.autodm.service;

import com.autodm.entity.AutomationRule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;


@Component
public class AutomationRuleCache {

    private static final int DEFAULT_MAX_ACCOUNTS = 10_000;

    private final ConcurrentHashMap<Long, CacheEntry> entries = new ConcurrentHashMap<>();
    private final long ttlMillis;
    private final int maxAccounts;
    private final Clock clock;

    @Autowired
    public AutomationRuleCache(
            @Value("${app.cache.rules-ttl-seconds:30}") int ttlSeconds
    ) {
        this(ttlSeconds, DEFAULT_MAX_ACCOUNTS, Clock.systemUTC());
    }

    AutomationRuleCache(int ttlSeconds, int maxAccounts, Clock clock) {
        this.ttlMillis = Math.max(0, ttlSeconds) * 1000L;
        this.maxAccounts = Math.max(1, maxAccounts);
        this.clock = clock;
    }

    public List<AutomationRule> getOrLoad(Long accountId, Supplier<List<AutomationRule>> loader) {
        if (accountId == null || ttlMillis <= 0) {
            return loader.get();
        }

        long now = clock.millis();
        CacheEntry existing = entries.get(accountId);
        if (existing != null && existing.expiresAtMillis > now) {
            return existing.rules;
        }

        List<AutomationRule> loaded = snapshot(loader.get());
        if (entries.size() >= maxAccounts) {
            evictExpired(now);
            if (entries.size() >= maxAccounts) {
                entries.clear();
            }
        }
        entries.put(accountId, new CacheEntry(loaded, now + ttlMillis));
        return loaded;
    }

    public void evict(Long accountId) {
        if (accountId != null) {
            entries.remove(accountId);
        }
    }

    public void evictAll() {
        entries.clear();
    }

    private void evictExpired(long now) {
        entries.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
    }

    private static List<AutomationRule> snapshot(List<AutomationRule> rules) {
        if (rules == null || rules.isEmpty()) {
            return List.of();
        }
        return rules.stream()
                .map(rule -> AutomationRule.builder()
                        .id(rule.getId())
                        .keyword(rule.getKeyword())
                        .matchType(rule.getMatchType())
                        .mediaId(rule.getMediaId())
                        .replyMessage(rule.getReplyMessage())
                        .active(rule.isActive())
                        .priority(rule.getPriority())
                        .createdAt(rule.getCreatedAt())
                        .build())
                .toList();
    }

    private record CacheEntry(List<AutomationRule> rules, long expiresAtMillis) {
    }
}
