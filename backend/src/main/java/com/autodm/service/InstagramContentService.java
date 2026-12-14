package com.autodm.service;

import com.autodm.dto.InstagramMediaItemResponse;
import com.autodm.dto.InstagramMediaPageResponse;
import com.autodm.dto.MetaMediaListResponse;
import com.autodm.dto.MetaMediaListResponse.MetaMediaItem;
import com.autodm.entity.InstagramAccount;
import com.autodm.enums.InstagramContentType;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;
import com.autodm.service.InstagramMediaClient.ThumbnailPayload;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * Fetches a creator's Instagram Posts, Reels, and Stories for a connected account.
 * Database lookups complete before external Meta HTTP calls so no DB connection is held
 * during network I/O, and raw Meta responses are cached briefly per account.
 */
@Slf4j
@Service
public class InstagramContentService {

    private static final int MAX_FILTER_PAGES = 2;
    private static final int SHARED_MEDIA_FETCH_LIMIT = 50;

    private final UserRepository userRepository;
    private final InstagramAccountRepository accountRepository;
    private final InstagramAccessTokenService accessTokenService;
    private final InstagramMediaClient mediaClient;
    private final InstagramMediaCache mediaCache;

    public InstagramContentService(
            UserRepository userRepository,
            InstagramAccountRepository accountRepository,
            InstagramAccessTokenService accessTokenService,
            InstagramMediaClient mediaClient
    ) {
        this(userRepository, accountRepository, accessTokenService, mediaClient, new InstagramMediaCache(0));
    }

    @Autowired
    public InstagramContentService(
            UserRepository userRepository,
            InstagramAccountRepository accountRepository,
            InstagramAccessTokenService accessTokenService,
            InstagramMediaClient mediaClient,
            InstagramMediaCache mediaCache
    ) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.accessTokenService = accessTokenService;
        this.mediaClient = mediaClient;
        this.mediaCache = mediaCache;
    }

    public InstagramMediaPageResponse getAccountMedia(
            String email,
            Long accountId,
            InstagramContentType contentType,
            Integer limit,
            String after,
            String before
    ) {
        return getAccountMedia(email, accountId, contentType, limit, after, before, false);
    }

    public InstagramMediaPageResponse getAccountMedia(
            String email,
            Long accountId,
            InstagramContentType contentType,
            Integer limit,
            String after,
            String before,
            boolean refresh
    ) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Authenticated user is required");
        }
        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException("Invalid Instagram account ID");
        }

        InstagramContentType effectiveType = contentType == null ? InstagramContentType.ALL : contentType;
        int effectiveLimit = validateLimit(limit);

        Long userId = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"))
                .getId();

        InstagramAccount account = accountRepository.findByIdAndUser_Id(accountId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Instagram account not found"));

        if (refresh) {
            mediaCache.evictAccount(account.getId());
        }

        String accessToken = resolveAccessToken(userId, account);

        if (effectiveType == InstagramContentType.STORY) {
            MetaMediaListResponse rawPage = fetchStoriesPage(account, accessToken, effectiveLimit, after, before);
            List<InstagramMediaItemResponse> items = mapItems(rawPage, InstagramContentType.STORY, account.getUsername());
            return buildPageResponse(account, effectiveType, items, rawPage);
        }

        return fetchMediaWithFilter(account, accessToken, effectiveType, effectiveLimit, after, before);
    }

    public ThumbnailPayload getMediaThumbnail(
            String email,
            Long accountId,
            String mediaId
    ) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Authenticated user is required");
        }
        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException("Invalid Instagram account ID");
        }
        if (mediaId == null || !mediaId.matches("[0-9]{1,100}")) {
            throw new IllegalArgumentException("Invalid Instagram media ID");
        }

        Long userId = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"))
                .getId();

        InstagramAccount account = accountRepository.findByIdAndUser_Id(accountId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Instagram account not found"));

        String accessToken = resolveAccessToken(userId, account);
        ThumbnailPayload payload = mediaCache.getOrLoadThumbnail(
                account.getId(), mediaId, () -> loadThumbnail(account, mediaId, accessToken));
        if (payload == null) {
            throw new InstagramContentException(HttpStatus.BAD_GATEWAY, "Unable to load media thumbnail");
        }
        return payload;
    }

    private ThumbnailPayload loadThumbnail(InstagramAccount account, String mediaId, String accessToken) {
        String cachedImageUrl = mediaCache.findMediaItem(account.getId(), mediaId)
                .map(InstagramContentService::resolvePreviewImageUrl)
                .orElse(null);
        String cachedFailure = null;
        if (cachedImageUrl != null) {
            try {
                return mediaClient.downloadThumbnail(cachedImageUrl);
            } catch (IllegalArgumentException | IllegalStateException ex) {
                cachedFailure = ex.getMessage();
            }
        }

        MetaMediaItem freshItem;
        try {
            freshItem = mediaClient.fetchMediaItem(mediaId, accessToken);
        } catch (IllegalStateException ex) {
            throw mapMetaException(ex, account.getIgUserId());
        }

        String imageUrl = resolvePreviewImageUrl(freshItem);
        if (imageUrl == null) {
            throw new InstagramContentException(HttpStatus.NOT_FOUND, "Thumbnail not available for this media item");
        }

        if (imageUrl.equals(cachedImageUrl)) {
            log.warn("Thumbnail download failed for mediaId={} reason={}", mediaId, cachedFailure);
            return null;
        }

        try {
            return mediaClient.downloadThumbnail(imageUrl);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            log.warn("Thumbnail download failed for mediaId={} reason={}", mediaId, ex.getMessage());
            return null;
        }
    }

    private static String resolvePreviewImageUrl(MetaMediaItem item) {
        if (item == null) {
            return null;
        }
        if (item.thumbnailUrl() != null && !item.thumbnailUrl().isBlank()) {
            return item.thumbnailUrl().strip();
        }
        if (!"VIDEO".equalsIgnoreCase(item.mediaType())
                && item.mediaUrl() != null
                && !item.mediaUrl().isBlank()) {
            return item.mediaUrl().strip();
        }
        return null;
    }

    private InstagramMediaPageResponse fetchMediaWithFilter(
            InstagramAccount account,
            String accessToken,
            InstagramContentType effectiveType,
            int requestedLimit,
            String after,
            String before
    ) {
        int fetchLimit = resolveMediaFetchLimit(effectiveType, requestedLimit, after, before);
        String currentAfter = after;
        String currentBefore = before;

        MetaMediaListResponse rawPage = null;
        List<InstagramMediaItemResponse> items = List.of();

        int maxAttempts = (effectiveType == InstagramContentType.ALL || currentBefore != null)
                ? 1
                : MAX_FILTER_PAGES;

        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            rawPage = fetchMediaPage(account, accessToken, fetchLimit, currentAfter, currentBefore);
            items = mapItems(rawPage, effectiveType, account.getUsername());

            if (!items.isEmpty()) {
                break;
            }

            String nextAfter = extractNextCursor(rawPage);
            if (nextAfter == null || nextAfter.equals(currentAfter)) {
                break;
            }
            currentAfter = nextAfter;
            currentBefore = null;
        }

        return buildPageResponse(account, effectiveType, items, rawPage);
    }

    private static int resolveMediaFetchLimit(
            InstagramContentType effectiveType,
            int requestedLimit,
            String after,
            String before
    ) {
        if (after == null && before == null && effectiveType != InstagramContentType.ALL && requestedLimit < SHARED_MEDIA_FETCH_LIMIT) {
            return SHARED_MEDIA_FETCH_LIMIT;
        }
        return requestedLimit;
    }

    private MetaMediaListResponse fetchMediaPage(
            InstagramAccount account,
            String accessToken,
            int limit,
            String after,
            String before
    ) {
        try {
            return mediaCache.getOrLoad(
                    account.getId(),
                    "media",
                    limit,
                    after,
                    before,
                    () -> mediaClient.fetchMedia(account.getIgUserId(), accessToken, limit, after, before)
            );
        } catch (IllegalStateException ex) {
            throw mapMetaException(ex, account.getIgUserId());
        }
    }

    private MetaMediaListResponse fetchStoriesPage(
            InstagramAccount account,
            String accessToken,
            int limit,
            String after,
            String before
    ) {
        try {
            return mediaCache.getOrLoad(
                    account.getId(),
                    "stories",
                    limit,
                    after,
                    before,
                    () -> mediaClient.fetchStories(account.getIgUserId(), accessToken, limit, after, before)
            );
        } catch (IllegalStateException ex) {
            throw mapMetaException(ex, account.getIgUserId());
        }
    }

    private String resolveAccessToken(Long userId, InstagramAccount account) {
        try {
            return accessTokenService.getAccessToken(userId, account.getId(), account.getIgUserId());
        } catch (IllegalStateException ex) {
            String code = ex.getMessage();
            if ("ACCESS_TOKEN_EXPIRED".equals(code)) {
                throw new InstagramContentException(
                        HttpStatus.UNAUTHORIZED,
                        "Instagram access token expired. Please reconnect your account."
                );
            }
            if ("ACCESS_TOKEN_NOT_AVAILABLE".equals(code) || "INVALID_ACCESS_TOKEN".equals(code)) {
                throw new InstagramContentException(
                        HttpStatus.UNAUTHORIZED,
                        "Instagram access token is unavailable. Please reconnect your account."
                );
            }
            throw new InstagramContentException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to access Instagram credentials"
            );
        }
    }

    private InstagramContentException mapMetaException(IllegalStateException ex, String igUserId) {
        String code = ex.getMessage();
        log.warn("Meta media fetch failed for igUserId={} code={}", igUserId, code);

        if ("MEDIA_HTTP_429".equals(code)) {
            return new InstagramContentException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Meta API rate limit reached. Please try again shortly."
            );
        }
        if ("MEDIA_HTTP_401".equals(code) || "MEDIA_HTTP_403".equals(code)) {
            return new InstagramContentException(
                    HttpStatus.BAD_GATEWAY,
                    "Meta rejected the Instagram media request. Please verify permissions or reconnect."
            );
        }
        return new InstagramContentException(
                HttpStatus.BAD_GATEWAY,
                "Failed to fetch Instagram media from Meta API"
        );
    }

    private static int validateLimit(Integer limit) {
        if (limit == null) {
            return InstagramMediaClient.DEFAULT_LIMIT;
        }
        if (limit < 1 || limit > InstagramMediaClient.MAX_LIMIT) {
            throw new IllegalArgumentException(
                    "Limit must be between 1 and " + InstagramMediaClient.MAX_LIMIT
            );
        }
        return limit;
    }

    private static List<InstagramMediaItemResponse> mapItems(
            MetaMediaListResponse rawPage,
            InstagramContentType requestedType,
            String accountUsername
    ) {
        if (rawPage == null || rawPage.data() == null || rawPage.data().isEmpty()) {
            return List.of();
        }

        return rawPage.data().stream()
                .filter(Objects::nonNull)
                .map(item -> toItemResponse(item, requestedType, accountUsername))
                .filter(Objects::nonNull)
                .toList();
    }

    private static InstagramMediaItemResponse toItemResponse(
            MetaMediaItem item,
            InstagramContentType requestedType,
            String accountUsername
    ) {
        if (item.id() == null || item.id().isBlank()) {
            return null;
        }

        String itemCategory = classifyItem(item, requestedType);
        if (requestedType != InstagramContentType.ALL && !requestedType.name().equals(itemCategory)) {
            return null;
        }

        String resolvedUsername = (item.username() != null && !item.username().isBlank())
                ? item.username()
                : accountUsername;

        return new InstagramMediaItemResponse(
                item.id(),
                itemCategory,
                item.mediaType(),
                item.mediaProductType(),
                item.caption(),
                item.mediaUrl(),
                item.thumbnailUrl(),
                item.permalink(),
                item.timestamp(),
                resolvedUsername
        );
    }

    private static String classifyItem(MetaMediaItem item, InstagramContentType requestedType) {
        if (requestedType == InstagramContentType.STORY) {
            return InstagramContentType.STORY.name();
        }
        String productType = item.mediaProductType();
        if ("REELS".equalsIgnoreCase(productType)) {
            return InstagramContentType.REEL.name();
        }
        if ("STORY".equalsIgnoreCase(productType)) {
            return InstagramContentType.STORY.name();
        }
        return InstagramContentType.POST.name();
    }

    private static InstagramMediaPageResponse buildPageResponse(
            InstagramAccount account,
            InstagramContentType effectiveType,
            List<InstagramMediaItemResponse> items,
            MetaMediaListResponse rawPage
    ) {
        String nextCursor = extractNextCursor(rawPage);
        String previousCursor = extractPreviousCursor(rawPage);
        boolean hasNext = nextCursor != null;

        return new InstagramMediaPageResponse(
                account.getId(),
                account.getIgUserId(),
                account.getUsername(),
                effectiveType.name(),
                items,
                nextCursor,
                previousCursor,
                hasNext
        );
    }

    private static String extractNextCursor(MetaMediaListResponse rawPage) {
        if (rawPage == null || rawPage.paging() == null) {
            return null;
        }
        var paging = rawPage.paging();
        if (paging.next() == null || paging.next().isBlank() || paging.cursors() == null) {
            return null;
        }
        String after = paging.cursors().after();
        return (after == null || after.isBlank()) ? null : after;
    }

    private static String extractPreviousCursor(MetaMediaListResponse rawPage) {
        if (rawPage == null || rawPage.paging() == null) {
            return null;
        }
        var paging = rawPage.paging();
        if (paging.previous() == null || paging.previous().isBlank() || paging.cursors() == null) {
            return null;
        }
        String before = paging.cursors().before();
        return (before == null || before.isBlank()) ? null : before;
    }

    @Getter
    public static class InstagramContentException extends RuntimeException {
        private final HttpStatus status;

        public InstagramContentException(HttpStatus status, String message) {
            super(message);
            this.status = status;
        }
    }
}
