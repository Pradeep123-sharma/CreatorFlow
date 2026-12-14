package com.autodm.service;

import com.autodm.dto.MetaMediaListResponse;
import com.autodm.dto.MetaMediaListResponse.MetaMediaItem;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * HTTP client for fetching a creator's Instagram media (Posts, Reels) and Stories
 * from the Meta Graph API.
 */
@Slf4j
@Service
public class InstagramMediaClient {

    static final String MEDIA_FIELDS =
            "id,caption,media_type,media_product_type,media_url,thumbnail_url,permalink,timestamp";

    static final int DEFAULT_LIMIT = 25;
    static final int MAX_LIMIT = 100;
    private static final int MAX_CURSOR_LENGTH = 512;
    private static final int MAX_THUMBNAIL_BYTES = 5 * 1024 * 1024;
    private static final int MAX_CDN_REDIRECTS = 3;
    private static final List<String> ALLOWED_CDN_HOSTS = List.of(
            "cdninstagram.com",
            "fbcdn.net",
            "fbsbx.com",
            "instagram.com",
            "facebook.com"
    );

    private final RestClient restClient;
    private final RestClient cdnRestClient;
    private final String apiVersion;

    @Autowired
    public InstagramMediaClient(
            @Qualifier("instagramMessagingRestClient") RestClient restClient,
            @Value("${meta.messaging.api-version}") String apiVersion
    ) {
        this(restClient, createDefaultCdnRestClient(), apiVersion);
    }

    InstagramMediaClient(
            RestClient restClient,
            RestClient cdnRestClient,
            String apiVersion
    ) {
        if (apiVersion == null || !apiVersion.matches("v[0-9]+\\.[0-9]+")) {
            throw new IllegalArgumentException("INVALID_META_API_VERSION");
        }
        this.restClient = restClient;
        this.cdnRestClient = cdnRestClient;
        this.apiVersion = apiVersion;
    }

    private static RestClient createDefaultCdnRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
                super.prepareConnection(connection, httpMethod);
                connection.setInstanceFollowRedirects(false);
            }
        };
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    /**
     * Fetches a page of creator posts and reels from {@code /{version}/{igUserId}/media}.
     */
    public MetaMediaListResponse fetchMedia(
            String igUserId,
            String accessToken,
            int limit,
            String after,
            String before
    ) {
        return fetchEdge("media", igUserId, accessToken, limit, after, before);
    }

    /**
     * Fetches a page of active creator stories from {@code /{version}/{igUserId}/stories}.
     */
    public MetaMediaListResponse fetchStories(
            String igUserId,
            String accessToken,
            int limit,
            String after,
            String before
    ) {
        return fetchEdge("stories", igUserId, accessToken, limit, after, before);
    }

    /**
     * Fetches metadata for a single Instagram media object by ID.
     */
    public MetaMediaItem fetchMediaItem(String mediaId, String accessToken) {
        validateInstagramId(mediaId);
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("ACCESS_TOKEN_REQUIRED");
        }

        try {
            var response = restClient.get()
                    .uri(builder -> builder
                            .path("/{version}/{mediaId}")
                            .queryParam("fields", MEDIA_FIELDS)
                            .build(apiVersion, mediaId))
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(MetaMediaItem.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new IllegalStateException("META_MEDIA_FETCH_FAILED");
            }
            return response.getBody();
        } catch (RestClientResponseException exception) {
            throw new IllegalStateException("MEDIA_HTTP_" + exception.getStatusCode().value());
        } catch (RestClientException exception) {
            throw new IllegalStateException("META_MEDIA_FETCH_FAILED");
        }
    }

    /**
     * Downloads an image thumbnail from a validated Meta/Instagram CDN URL.
     */
    public ThumbnailPayload downloadThumbnail(String imageUrl) {
        URI currentUri = validateAllowedCdnUri(imageUrl);
        try {
            for (int hop = 0; hop <= MAX_CDN_REDIRECTS; hop++) {
                URI requestUri = currentUri;
                var response = cdnRestClient.get()
                        .uri(requestUri)
                        .headers(headers -> {
                            headers.set(HttpHeaders.ACCEPT, "image/webp,image/apng,image/*,*/*;q=0.8");
                            headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0");
                        })
                        .retrieve()
                        .toEntity(byte[].class);

                if (response.getStatusCode().is3xxRedirection()) {
                    URI location = response.getHeaders().getLocation();
                    if (location == null || hop == MAX_CDN_REDIRECTS) {
                        log.warn("Thumbnail redirect unusable for host={} status={} hop={}",
                                requestUri.getHost(), response.getStatusCode().value(), hop);
                        throw new IllegalStateException("META_THUMBNAIL_FETCH_FAILED");
                    }
                    URI resolved = requestUri.resolve(location);
                    currentUri = validateAllowedCdnUri(resolved.toString());
                    continue;
                }

                if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null || response.getBody().length == 0) {
                    log.warn("Thumbnail fetch non-2xx or empty for host={} status={}",
                            requestUri.getHost(), response.getStatusCode().value());
                    throw new IllegalStateException("META_THUMBNAIL_FETCH_FAILED");
                }

                byte[] bytes = response.getBody();
                if (bytes.length > MAX_THUMBNAIL_BYTES) {
                    throw new IllegalStateException("META_THUMBNAIL_TOO_LARGE");
                }

                MediaType contentType = response.getHeaders().getContentType();
                if (contentType == null || !"image".equalsIgnoreCase(contentType.getType())) {
                    log.warn("Thumbnail returned non-image contentType={} for host={}",
                            contentType, requestUri.getHost());
                    throw new IllegalStateException("META_THUMBNAIL_INVALID_TYPE");
                }

                return new ThumbnailPayload(bytes, contentType.toString());
            }
            throw new IllegalStateException("META_THUMBNAIL_FETCH_FAILED");
        } catch (RestClientResponseException exception) {
            log.debug("Thumbnail CDN HTTP {} for host={}",
                    exception.getStatusCode().value(), currentUri.getHost());
            throw new IllegalStateException("THUMBNAIL_HTTP_" + exception.getStatusCode().value());
        } catch (RestClientException exception) {
            log.debug("Thumbnail CDN request error for host={} type={}",
                    currentUri.getHost(), exception.getClass().getSimpleName());
            throw new IllegalStateException("META_THUMBNAIL_FETCH_FAILED");
        }
    }

    static URI validateAllowedCdnUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("INVALID_THUMBNAIL_URL");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.strip());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("INVALID_THUMBNAIL_URL");
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || !"https".equalsIgnoreCase(scheme)
                || host == null || host.isBlank()
                || uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("INVALID_THUMBNAIL_URL");
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        boolean allowed = ALLOWED_CDN_HOSTS.stream().anyMatch(domain ->
                normalizedHost.equals(domain) || normalizedHost.endsWith("." + domain));
        if (!allowed) {
            throw new IllegalArgumentException("DISALLOWED_THUMBNAIL_HOST");
        }
        return uri;
    }

    private MetaMediaListResponse fetchEdge(
            String edge,
            String igUserId,
            String accessToken,
            int limit,
            String after,
            String before
    ) {
        validateInstagramId(igUserId);
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("ACCESS_TOKEN_REQUIRED");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Limit must be between 1 and " + MAX_LIMIT);
        }

        String normalizedAfter = normalizeCursor(after, "after");
        String normalizedBefore = normalizeCursor(before, "before");
        if (normalizedAfter != null && normalizedBefore != null) {
            throw new IllegalArgumentException("Only one pagination cursor (after or before) may be specified");
        }

        try {
            var response = restClient.get()
                    .uri(builder -> {
                        var uriBuilder = builder
                                .path("/{version}/{igUserId}/{edge}")
                                .queryParam("fields", MEDIA_FIELDS)
                                .queryParam("limit", limit);
                        if (normalizedAfter != null) {
                            uriBuilder.queryParam("after", normalizedAfter);
                        } else if (normalizedBefore != null) {
                            uriBuilder.queryParam("before", normalizedBefore);
                        }
                        return uriBuilder.build(apiVersion, igUserId, edge);
                    })
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(MetaMediaListResponse.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new IllegalStateException("META_MEDIA_FETCH_FAILED");
            }

            return response.getBody();
        } catch (RestClientResponseException exception) {
            throw new IllegalStateException("MEDIA_HTTP_" + exception.getStatusCode().value());
        } catch (RestClientException exception) {
            throw new IllegalStateException("META_MEDIA_FETCH_FAILED");
        }
    }

    private static void validateInstagramId(String id) {
        if (id == null || !id.matches("[0-9]{1,100}")) {
            throw new IllegalArgumentException("INVALID_INSTAGRAM_ID");
        }
    }

    private static String normalizeCursor(String cursor, String name) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        String trimmed = cursor.strip();
        if (trimmed.length() > MAX_CURSOR_LENGTH || trimmed.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("Invalid pagination cursor: " + name);
        }
        return trimmed;
    }

    public record ThumbnailPayload(byte[] data, String contentType) {
    }
}
