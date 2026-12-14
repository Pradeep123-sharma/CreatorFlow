package com.autodm.service;

import com.autodm.entity.AutomationDmCard;
import com.autodm.entity.AutomationKeyword;
import com.autodm.entity.AutomationPublicReply;
import com.autodm.entity.AutomationReplyVariant;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.AutomationRuleMedia;
import com.autodm.entity.DmCardButton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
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
                        .keywords(snapshotKeywords(rule.getKeywords()))
                        .mediaId(rule.getMediaId())
                        .targetMedia(snapshotTargetMedia(rule.getTargetMedia()))
                        .replyVariants(snapshotReplyVariants(rule.getReplyVariants()))
                        .publicReplies(snapshotPublicReplies(rule.getPublicReplies()))
                        .dmCard(snapshotDmCard(rule.getDmCard()))
                        .active(rule.isActive())
                        .priority(rule.getPriority())
                        .followGateEnabled(rule.isFollowGateEnabled())
                        .followGateMessage(rule.getFollowGateMessage())
                        .followGateFollowButtonTitle(rule.getFollowGateFollowButtonTitle())
                        .followGateDoneButtonTitle(rule.getFollowGateDoneButtonTitle())
                        .createdAt(rule.getCreatedAt())
                        .build())
                .toList();
    }

    private static AutomationDmCard snapshotDmCard(AutomationDmCard card) {
        if (card == null) {
            return null;
        }
        List<DmCardButton> copiedButtons = card.getButtons() == null
                ? List.of()
                : card.getButtons().stream()
                .filter(Objects::nonNull)
                .map(btn -> DmCardButton.builder()
                        .id(btn.getId())
                        .buttonType(btn.getButtonType())
                        .title(btn.getTitle())
                        .url(btn.getUrl())
                        .payload(btn.getPayload())
                        .position(btn.getPosition())
                        .build())
                .toList();

        return AutomationDmCard.builder()
                .id(card.getId())
                .templateType(card.getTemplateType())
                .title(card.getTitle())
                .subtitle(card.getSubtitle())
                .imageUrl(card.getImageUrl())
                .defaultActionUrl(card.getDefaultActionUrl())
                .active(card.isActive())
                .buttons(copiedButtons)
                .build();
    }

    private static List<AutomationReplyVariant> snapshotReplyVariants(List<AutomationReplyVariant> variants) {
        if (variants == null || variants.isEmpty()) {
            return List.of();
        }
        return variants.stream()
                .filter(Objects::nonNull)
                .map(variant -> AutomationReplyVariant.builder()
                        .id(variant.getId())
                        .replyMessage(variant.getReplyMessage())
                        .weight(variant.getWeight())
                        .position(variant.getPosition())
                        .active(variant.isActive())
                        .build())
                .toList();
    }

    private static List<AutomationKeyword> snapshotKeywords(List<AutomationKeyword> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return List.of();
        }
        return keywords.stream()
                .filter(Objects::nonNull)
                .map(kw -> AutomationKeyword.builder()
                        .id(kw.getId())
                        .keyword(kw.getKeyword())
                        .matchType(kw.getMatchType())
                        .build())
                .toList();
    }

    private static List<AutomationPublicReply> snapshotPublicReplies(List<AutomationPublicReply> publicReplies) {
        if (publicReplies == null || publicReplies.isEmpty()) {
            return List.of();
        }
        return publicReplies.stream()
                .filter(Objects::nonNull)
                .map(reply -> AutomationPublicReply.builder()
                        .id(reply.getId())
                        .replyMessage(reply.getReplyMessage())
                        .position(reply.getPosition())
                        .active(reply.isActive())
                        .build())
                .toList();
    }

    private static List<AutomationRuleMedia> snapshotTargetMedia(List<AutomationRuleMedia> targetMedia) {
        if (targetMedia == null || targetMedia.isEmpty()) {
            return List.of();
        }
        return targetMedia.stream()
                .filter(Objects::nonNull)
                .map(media -> AutomationRuleMedia.builder()
                        .id(media.getId())
                        .mediaId(media.getMediaId())
                        .build())
                .toList();
    }

    private record CacheEntry(List<AutomationRule> rules, long expiresAtMillis) {
    }
}
