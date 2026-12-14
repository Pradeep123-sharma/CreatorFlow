package com.autodm.service;

import com.autodm.dto.MetaMediaListResponse;
import com.autodm.service.InstagramMediaClient.ThumbnailPayload;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Short-lived in-memory cache for Meta Graph API media pages per Instagram account.
 * Avoids repeated Meta round-trips when users switch between All, Reels, Posts, and Stories tabs.
 */
@Component
public class InstagramMediaCache {

    private static final int DEFAULT_MAX_ENTRIES = 2_000;
    private static final long THUMBNAIL_FAILURE_TTL_MILLIS = Duration.ofSeconds(30).toMillis();

    private final ConcurrentHashMap<CacheKey, CacheEntry> entries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<ThumbnailKey, CompletableFuture<ThumbnailPayload>> thumbnailLoads =
            new ConcurrentHashMap<>();
    private final LinkedHashMap<ThumbnailKey, Long> thumbnailFailures = new LinkedHashMap<>();
    private final long ttlMillis;
    private final int maxEntries;
    private final Clock clock;

    @Autowired
    public InstagramMediaCache(
            @Value("${app.cache.media-ttl-seconds:60}") int ttlSeconds
    ) {
        this(ttlSeconds, DEFAULT_MAX_ENTRIES, Clock.systemUTC());
    }

    InstagramMediaCache(int ttlSeconds, int maxEntries, Clock clock) {
        this.ttlMillis = Math.max(0, ttlSeconds) * 1000L;
        this.maxEntries = Math.max(1, maxEntries);
        this.clock = clock;
    }

    public MetaMediaListResponse getOrLoad(
            Long accountId,
            String edge,
            int limit,
            String after,
            String before,
            Supplier<MetaMediaListResponse> loader
    ) {
        if (accountId == null || ttlMillis <= 0) {
            return loader.get();
        }

        long now = clock.millis();
        CacheKey key = new CacheKey(accountId, edge, limit, after, before);
        CacheEntry existing = entries.get(key);
        if (existing != null && existing.expiresAtMillis > now) {
            return existing.response;
        }

        AtomicReference<MetaMediaListResponse> loadedRef = new AtomicReference<>();
        CacheEntry entry = entries.compute(key, (k, current) -> {
            long currentNow = clock.millis();
            if (current != null && current.expiresAtMillis > currentNow) {
                loadedRef.set(current.response);
                return current;
            }
            MetaMediaListResponse fresh = loader.get();
            loadedRef.set(fresh);
            return new CacheEntry(fresh, currentNow + ttlMillis);
        });

        if (entries.size() > maxEntries) {
            evictExpired(clock.millis());
            if (entries.size() > maxEntries) {
                entries.clear();
            }
        }

        return loadedRef.get() != null ? loadedRef.get() : entry.response;
    }

    public void evictAccount(Long accountId) {
        if (accountId != null) {
            entries.keySet().removeIf(key -> accountId.equals(key.accountId()));
        }
    }

    // A null result marks a failed CDN download. Successful bytes are shared only while loading.
    ThumbnailPayload getOrLoadThumbnail(Long accountId, String mediaId, Supplier<ThumbnailPayload> loader) {
        var key = new ThumbnailKey(accountId, mediaId);
        var load = new CompletableFuture<ThumbnailPayload>();
        var existing = thumbnailLoads.putIfAbsent(key, load);
        if (existing != null) {
            try {
                return existing.join();
            } catch (CompletionException ex) {
                if (ex.getCause() instanceof RuntimeException cause) {
                    throw cause;
                }
                throw ex;
            }
        }

        try {
            ThumbnailPayload result = null;
            if (!isThumbnailCoolingDown(key)) {
                result = loader.get();
                if (result == null) {
                    rememberThumbnailFailure(key);
                }
            }
            load.complete(result);
            return result;
        } catch (RuntimeException | Error ex) {
            load.completeExceptionally(ex);
            throw ex;
        } finally {
            thumbnailLoads.remove(key, load);
        }
    }

    private boolean isThumbnailCoolingDown(ThumbnailKey key) {
        synchronized (thumbnailFailures) {
            Long expiresAt = thumbnailFailures.get(key);
            if (expiresAt == null) {
                return false;
            }
            if (expiresAt > clock.millis()) {
                return true;
            }
            thumbnailFailures.remove(key);
            return false;
        }
    }

    private void rememberThumbnailFailure(ThumbnailKey key) {
        synchronized (thumbnailFailures) {
            thumbnailFailures.put(key, clock.millis() + THUMBNAIL_FAILURE_TTL_MILLIS);
            if (thumbnailFailures.size() > maxEntries) {
                thumbnailFailures.pollFirstEntry();
            }
        }
    }

    public java.util.Optional<MetaMediaListResponse.MetaMediaItem> findMediaItem(Long accountId, String mediaId) {
        if (accountId == null || mediaId == null || mediaId.isBlank()) {
            return java.util.Optional.empty();
        }
        long now = clock.millis();
        for (var mapEntry : entries.entrySet()) {
            CacheKey key = mapEntry.getKey();
            CacheEntry entry = mapEntry.getValue();
            if (!accountId.equals(key.accountId()) || entry.expiresAtMillis <= now || entry.response == null || entry.response.data() == null) {
                continue;
            }
            for (MetaMediaListResponse.MetaMediaItem item : entry.response.data()) {
                if (item != null && mediaId.equals(item.id())) {
                    return java.util.Optional.of(item);
                }
            }
        }
        return java.util.Optional.empty();
    }

    private void evictExpired(long now) {
        entries.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
    }

    private record CacheKey(
            Long accountId,
            String edge,
            int limit,
            String after,
            String before
    ) {
    }

    private record CacheEntry(
            MetaMediaListResponse response,
            long expiresAtMillis
    ) {
    }

    private record ThumbnailKey(Long accountId, String mediaId) {
    }
}
