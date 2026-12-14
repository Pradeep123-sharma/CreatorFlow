package com.autodm.controller;

import com.autodm.dto.InstagramMediaItemResponse;
import com.autodm.dto.InstagramMediaPageResponse;
import com.autodm.enums.InstagramContentType;
import com.autodm.service.InstagramContentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.security.Principal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InstagramContentControllerTest {

    private InstagramContentService contentService;
    private InstagramContentController controller;
    private Principal principal;

    @BeforeEach
    void setUp() {
        contentService = mock(InstagramContentService.class);
        controller = new InstagramContentController(contentService);
        principal = () -> "creator@example.com";
    }

    @Test
    void shouldFetchMediaPostsReelsAndStories() {
        var postsPage = samplePage("POST");
        var reelsPage = samplePage("REEL");
        var storiesPage = samplePage("STORY");
        var allPage = samplePage("ALL");

        when(contentService.getAccountMedia("creator@example.com", 42L, InstagramContentType.ALL, null, null, null, false))
                .thenReturn(allPage);
        when(contentService.getAccountMedia("creator@example.com", 42L, InstagramContentType.POST, 15, "c1", null, false))
                .thenReturn(postsPage);
        when(contentService.getAccountMedia("creator@example.com", 42L, InstagramContentType.REEL, null, null, null, false))
                .thenReturn(reelsPage);
        when(contentService.getAccountMedia("creator@example.com", 42L, InstagramContentType.STORY, null, null, null, false))
                .thenReturn(storiesPage);

        var mediaRes = controller.getMedia(principal, 42L, null, null, null, null);
        var postsRes = controller.getPosts(principal, 42L, 15, "c1", null);
        var reelsRes = controller.getReels(principal, 42L, null, null, null);
        var storiesRes = controller.getStories(principal, 42L, null, null, null);

        assertEquals(HttpStatus.OK, mediaRes.getStatusCode());
        assertEquals("ALL", mediaRes.getBody().contentType());
        assertEquals("no-store", mediaRes.getHeaders().getCacheControl());

        assertEquals(HttpStatus.OK, postsRes.getStatusCode());
        assertEquals("POST", postsRes.getBody().contentType());

        assertEquals(HttpStatus.OK, reelsRes.getStatusCode());
        assertEquals("REEL", reelsRes.getBody().contentType());

        assertEquals(HttpStatus.OK, storiesRes.getStatusCode());
        assertEquals("STORY", storiesRes.getBody().contentType());
    }

    @Test
    void shouldAcceptPluralTypeQueryParamsAndRejectInvalidType() {
        when(contentService.getAccountMedia("creator@example.com", 42L, InstagramContentType.REEL, null, null, null, false))
                .thenReturn(samplePage("REEL"));

        var res = controller.getMedia(principal, 42L, "reels", null, null, null);
        assertEquals(HttpStatus.OK, res.getStatusCode());

        assertThrows(IllegalArgumentException.class,
                () -> controller.getMedia(principal, 42L, "videos", null, null, null));
    }

    @Test
    void shouldMapErrorsToExpectedHttpStatuses() {
        var notFoundRes = controller.handleIllegalArgumentException(
                new IllegalArgumentException("Instagram account not found"));
        assertEquals(HttpStatus.NOT_FOUND, notFoundRes.getStatusCode());

        var badRequestRes = controller.handleIllegalArgumentException(
                new IllegalArgumentException("Limit must be between 1 and 100"));
        assertEquals(HttpStatus.BAD_REQUEST, badRequestRes.getStatusCode());

        var unauthRes = controller.handleIllegalArgumentException(
                new IllegalArgumentException("Authenticated user is required"));
        assertEquals(HttpStatus.UNAUTHORIZED, unauthRes.getStatusCode());

        var metaRateLimitRes = controller.handleContentException(
                new InstagramContentService.InstagramContentException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Meta API rate limit reached. Please try again shortly."
                ));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, metaRateLimitRes.getStatusCode());
    }

    @Test
    void shouldServeMediaThumbnailWithImageContentType() {
        byte[] bytes = new byte[]{10, 20, 30};
        when(contentService.getMediaThumbnail("creator@example.com", 42L, "18000000000000001"))
                .thenReturn(new com.autodm.service.InstagramMediaClient.ThumbnailPayload(bytes, "image/jpeg"));

        var res = controller.getMediaThumbnail(principal, 42L, "18000000000000001");

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals(org.springframework.http.MediaType.IMAGE_JPEG, res.getHeaders().getContentType());
        assertArrayEquals(bytes, res.getBody());
    }

    private static InstagramMediaPageResponse samplePage(String type) {
        return new InstagramMediaPageResponse(
                42L,
                "17841400000000001",
                "creator_one",
                type,
                List.of(new InstagramMediaItemResponse(
                        "18000000000000001",
                        "ALL".equals(type) ? "POST" : type,
                        "IMAGE",
                        "FEED",
                        "Sample",
                        "https://cdn.example.com/1.jpg",
                        null,
                        "https://www.instagram.com/p/1/",
                        "2026-12-09T10:00:00+0000",
                        "creator_one"
                )),
                null,
                null,
                false
        );
    }
}
