package com.autodm.service;

import com.autodm.dto.MetaMediaListResponse;
import com.autodm.dto.MetaMediaListResponse.Cursors;
import com.autodm.dto.MetaMediaListResponse.MetaMediaItem;
import com.autodm.dto.MetaMediaListResponse.Paging;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.User;
import com.autodm.enums.InstagramContentType;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InstagramContentServiceTest {

    private UserRepository userRepository;
    private InstagramAccountRepository accountRepository;
    private InstagramAccessTokenService accessTokenService;
    private InstagramMediaClient mediaClient;

    private InstagramContentService contentService;

    private User user;
    private InstagramAccount account;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        accountRepository = mock(InstagramAccountRepository.class);
        accessTokenService = mock(InstagramAccessTokenService.class);
        mediaClient = mock(InstagramMediaClient.class);

        contentService = new InstagramContentService(
                userRepository,
                accountRepository,
                accessTokenService,
                mediaClient
        );

        user = User.builder().id(10L).email("creator@example.com").build();
        account = InstagramAccount.builder()
                .id(42L)
                .user(user)
                .igUserId("17841400000000001")
                .username("creator_one")
                .encryptedAccessToken("enc-token")
                .build();

        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepository.findByIdAndUser_Id(42L, 10L)).thenReturn(Optional.of(account));
        when(accessTokenService.getAccessToken(10L, 42L, "17841400000000001"))
                .thenReturn("plain-access-token");
    }

    @Test
    void shouldFetchAndClassifyAllMediaItems() {
        var raw = new MetaMediaListResponse(
                List.of(
                        item("1", "IMAGE", "FEED", "Post caption"),
                        item("2", "VIDEO", "REELS", "Reel caption")
                ),
                new Paging(new Cursors("prev1", "after1"), "https://graph.facebook.com/next", null)
        );

        when(mediaClient.fetchMedia("17841400000000001", "plain-access-token", 25, null, null))
                .thenReturn(raw);

        var response = contentService.getAccountMedia(
                "creator@example.com", 42L, InstagramContentType.ALL, null, null, null);

        assertEquals(42L, response.instagramAccountId());
        assertEquals("17841400000000001", response.igUserId());
        assertEquals("creator_one", response.username());
        assertEquals("ALL", response.contentType());
        assertEquals(2, response.items().size());
        assertEquals("POST", response.items().get(0).contentType());
        assertEquals("REEL", response.items().get(1).contentType());
        assertTrue(response.hasNext());
        assertEquals("after1", response.nextCursor());
        assertNull(response.previousCursor());
    }

    @Test
    void shouldFilterReelsAcrossMultiplePagesWhenFirstPageHasOnlyPosts() {
        var page1 = new MetaMediaListResponse(
                List.of(item("1", "IMAGE", "FEED", "Post 1")),
                new Paging(new Cursors(null, "cursor_page_2"), "https://graph.facebook.com/page2", null)
        );
        var page2 = new MetaMediaListResponse(
                List.of(
                        item("2", "CAROUSEL_ALBUM", "FEED", "Post 2"),
                        item("3", "VIDEO", "REELS", "Reel 1")
                ),
                new Paging(new Cursors("cursor_prev_2", "cursor_page_3"), null, "https://graph.facebook.com/page1")
        );

        when(mediaClient.fetchMedia("17841400000000001", "plain-access-token", 50, null, null))
                .thenReturn(page1);
        when(mediaClient.fetchMedia("17841400000000001", "plain-access-token", 50, "cursor_page_2", null))
                .thenReturn(page2);

        var response = contentService.getAccountMedia(
                "creator@example.com", 42L, InstagramContentType.REEL, 10, null, null);

        assertEquals("REEL", response.contentType());
        assertEquals(1, response.items().size());
        assertEquals("3", response.items().get(0).id());
        assertEquals("REEL", response.items().get(0).contentType());
        assertFalse(response.hasNext());
        assertNull(response.nextCursor());
        assertEquals("cursor_prev_2", response.previousCursor());
    }

    @Test
    void shouldReuseCachedMediaAcrossTabsAndBypassWhenRefreshTrue() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC);
        InstagramMediaCache cache = new InstagramMediaCache(60, 100, clock);
        InstagramContentService cachedService = new InstagramContentService(
                userRepository, accountRepository, accessTokenService, mediaClient, cache);

        var raw = new MetaMediaListResponse(
                List.of(
                        item("1", "IMAGE", "FEED", "Post 1"),
                        item("2", "VIDEO", "REELS", "Reel 1")
                ),
                null
        );

        when(mediaClient.fetchMedia("17841400000000001", "plain-access-token", 50, null, null))
                .thenReturn(raw);

        var reels = cachedService.getAccountMedia(
                "creator@example.com", 42L, InstagramContentType.REEL, 12, null, null, false);
        var posts = cachedService.getAccountMedia(
                "creator@example.com", 42L, InstagramContentType.POST, 12, null, null, false);
        var all = cachedService.getAccountMedia(
                "creator@example.com", 42L, InstagramContentType.ALL, 50, null, null, false);

        assertEquals(1, reels.items().size());
        assertEquals(1, posts.items().size());
        assertEquals(2, all.items().size());
        verify(mediaClient, times(1)).fetchMedia("17841400000000001", "plain-access-token", 50, null, null);

        cachedService.getAccountMedia(
                "creator@example.com", 42L, InstagramContentType.ALL, 50, null, null, true);
        verify(mediaClient, times(2)).fetchMedia("17841400000000001", "plain-access-token", 50, null, null);
    }

    @Test
    void shouldFetchStoriesFromStoriesEdge() {
        var stories = new MetaMediaListResponse(
                List.of(item("99", "IMAGE", null, null)),
                null
        );

        when(mediaClient.fetchStories("17841400000000001", "plain-access-token", 25, null, null))
                .thenReturn(stories);

        var response = contentService.getAccountMedia(
                "creator@example.com", 42L, InstagramContentType.STORY, null, null, null);

        assertEquals("STORY", response.contentType());
        assertEquals(1, response.items().size());
        assertEquals("STORY", response.items().get(0).contentType());
        verify(mediaClient).fetchStories("17841400000000001", "plain-access-token", 25, null, null);
        verifyNoMoreInteractions(mediaClient);
    }

    @Test
    void shouldRejectAccountOwnedByAnotherUser() {
        when(accountRepository.findByIdAndUser_Id(77L, 10L)).thenReturn(Optional.empty());

        var ex = assertThrows(IllegalArgumentException.class,
                () -> contentService.getAccountMedia("creator@example.com", 77L, InstagramContentType.POST, null, null, null));

        assertEquals("Instagram account not found", ex.getMessage());
        verifyNoInteractions(mediaClient);
    }

    @Test
    void shouldMapExpiredTokenToUnauthorizedContentException() {
        when(accessTokenService.getAccessToken(10L, 42L, "17841400000000001"))
                .thenThrow(new IllegalStateException("ACCESS_TOKEN_EXPIRED"));

        var ex = assertThrows(InstagramContentService.InstagramContentException.class,
                () -> contentService.getAccountMedia("creator@example.com", 42L, InstagramContentType.POST, null, null, null));

        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
        verifyNoInteractions(mediaClient);
    }

    @Test
    void shouldMapMetaRateLimitTo429ContentException() {
        when(mediaClient.fetchMedia("17841400000000001", "plain-access-token", 50, null, null))
                .thenThrow(new IllegalStateException("MEDIA_HTTP_429"));

        var ex = assertThrows(InstagramContentService.InstagramContentException.class,
                () -> contentService.getAccountMedia("creator@example.com", 42L, InstagramContentType.POST, null, null, null));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
    }

    @Test
    void shouldServeThumbnailFromCachedMediaWithoutExtraMetaLookup() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC);
        InstagramMediaCache cache = new InstagramMediaCache(60, 100, clock);
        InstagramContentService cachedService = new InstagramContentService(
                userRepository, accountRepository, accessTokenService, mediaClient, cache);

        var raw = new MetaMediaListResponse(
                List.of(new MetaMediaItem(
                        "18000000000000001",
                        "Reel caption",
                        "VIDEO",
                        "REELS",
                        "https://video.cdninstagram.com/reel.mp4",
                        "https://scontent.cdninstagram.com/thumb.jpg",
                        "https://www.instagram.com/reel/1/",
                        "2026-12-09T10:00:00+0000",
                        "creator_one"
                )),
                null
        );
        byte[] expectedBytes = new byte[]{7, 8, 9};
        when(mediaClient.fetchMedia("17841400000000001", "plain-access-token", 25, null, null))
                .thenReturn(raw);
        when(mediaClient.downloadThumbnail("https://scontent.cdninstagram.com/thumb.jpg"))
                .thenReturn(new InstagramMediaClient.ThumbnailPayload(expectedBytes, "image/jpeg"));

        cachedService.getAccountMedia("creator@example.com", 42L, InstagramContentType.ALL, null, null, null);
        var payload = cachedService.getMediaThumbnail("creator@example.com", 42L, "18000000000000001");

        assertArrayEquals(expectedBytes, payload.data());
        verify(mediaClient, never()).fetchMediaItem(anyString(), anyString());
    }

    @Test
    void shouldReturnNotFoundWhenVideoHasNoThumbnailUrl() {
        when(mediaClient.fetchMediaItem("18000000000000002", "plain-access-token"))
                .thenReturn(new MetaMediaItem(
                        "18000000000000002",
                        "Video without thumb",
                        "VIDEO",
                        "REELS",
                        "https://video.cdninstagram.com/reel.mp4",
                        null,
                        null,
                        null,
                        null
                ));

        var ex = assertThrows(InstagramContentService.InstagramContentException.class,
                () -> contentService.getMediaThumbnail("creator@example.com", 42L, "18000000000000002"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"THUMBNAIL_HTTP_502", "META_THUMBNAIL_FETCH_FAILED"})
    void shouldSkipDuplicateDownloadAndRecoverAfterCooldown(String failureCode) {
        String mediaId = "18000000000000001";
        String staleUrl = "https://scontent.cdninstagram.com/thumb.heic?token=old";
        String freshUrl = "https://scontent.cdninstagram.com/thumb.heic?token=new";
        Clock clock = mock(Clock.class);
        var cache = new InstagramMediaCache(60, 100, clock);
        var cachedService = new InstagramContentService(
                userRepository, accountRepository, accessTokenService, mediaClient, cache);
        var cachedItem = new MetaMediaItem(mediaId, null, "IMAGE", "FEED", staleUrl, null, null, null, null);
        var freshItem = new MetaMediaItem(mediaId, null, "IMAGE", "FEED", freshUrl, null, null, null, null);
        var payload = new InstagramMediaClient.ThumbnailPayload(new byte[]{1}, "image/heic");

        cache.getOrLoad(42L, "media", 25, null, null, () -> new MetaMediaListResponse(List.of(cachedItem), null));
        when(mediaClient.fetchMediaItem(mediaId, "plain-access-token")).thenReturn(cachedItem, freshItem);
        when(mediaClient.downloadThumbnail(staleUrl)).thenThrow(new IllegalStateException(failureCode));
        when(mediaClient.downloadThumbnail(freshUrl)).thenReturn(payload);

        var failure = assertThrows(InstagramContentService.InstagramContentException.class,
                () -> cachedService.getMediaThumbnail("creator@example.com", 42L, mediaId));
        assertEquals(HttpStatus.BAD_GATEWAY, failure.getStatus());

        when(clock.millis()).thenReturn(29_999L);
        var duringCooldown = assertThrows(InstagramContentService.InstagramContentException.class,
                () -> cachedService.getMediaThumbnail("creator@example.com", 42L, mediaId));
        assertEquals(HttpStatus.BAD_GATEWAY, duringCooldown.getStatus());
        verify(mediaClient, times(1)).downloadThumbnail(staleUrl);
        verify(mediaClient, times(1)).fetchMediaItem(mediaId, "plain-access-token");

        when(clock.millis()).thenReturn(30_000L);
        assertSame(payload, cachedService.getMediaThumbnail("creator@example.com", 42L, mediaId));
        verify(mediaClient).downloadThumbnail(freshUrl);
    }

    private static MetaMediaItem item(String id, String mediaType, String productType, String caption) {
        return new MetaMediaItem(
                id,
                caption,
                mediaType,
                productType,
                "https://cdn.example.com/" + id,
                null,
                "https://www.instagram.com/p/" + id,
                "2026-12-09T10:00:00+0000",
                null
        );
    }
}
