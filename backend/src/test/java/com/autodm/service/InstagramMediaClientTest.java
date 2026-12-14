package com.autodm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class InstagramMediaClientTest {

    private static final String IG_USER_ID = "17841400000000001";
    private static final String ACCESS_TOKEN = "dummy-media-access-token";

    private MockRestServiceServer server;
    private InstagramMediaClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://example.com");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new InstagramMediaClient(builder.build(), "v25.0");
    }

    @Test
    void shouldFetchMediaSuccessfullyWithAfterCursor() {
        String expectedUrl = "https://example.com/v25.0/" + IG_USER_ID
                + "/media?fields=id,caption,media_type,media_product_type,media_url,thumbnail_url,permalink,timestamp"
                + "&limit=10&after=cursor_next_1";

        server.expect(requestTo(expectedUrl))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            {
                              "id": "18000000000000001",
                              "caption": "Hello Reel",
                              "media_type": "VIDEO",
                              "media_product_type": "REELS",
                              "media_url": "https://cdn.example.com/reel.mp4",
                              "thumbnail_url": "https://cdn.example.com/reel.jpg",
                              "permalink": "https://www.instagram.com/reel/abc/",
                              "timestamp": "2026-12-01T10:00:00+0000",
                              "username": "creator_one"
                            }
                          ],
                          "paging": {
                            "cursors": {
                              "before": "cursor_prev_1",
                              "after": "cursor_next_2"
                            },
                            "next": "https://graph.facebook.com/next"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        var response = client.fetchMedia(IG_USER_ID, ACCESS_TOKEN, 10, "cursor_next_1", null);

        assertNotNull(response);
        assertEquals(1, response.data().size());
        assertEquals("18000000000000001", response.data().get(0).id());
        assertEquals("REELS", response.data().get(0).mediaProductType());
        assertEquals("cursor_next_2", response.paging().cursors().after());
        server.verify();
    }

    @Test
    void shouldFetchStoriesSuccessfullyWithBeforeCursor() {
        String expectedUrl = "https://example.com/v25.0/" + IG_USER_ID
                + "/stories?fields=id,caption,media_type,media_product_type,media_url,thumbnail_url,permalink,timestamp"
                + "&limit=25&before=cursor_prev_1";

        server.expect(requestTo(expectedUrl))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            {
                              "id": "18000000000000099",
                              "media_type": "IMAGE",
                              "media_product_type": "STORY",
                              "media_url": "https://cdn.example.com/story.jpg",
                              "timestamp": "2026-12-09T09:00:00+0000",
                              "username": "creator_one"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        var response = client.fetchStories(IG_USER_ID, ACCESS_TOKEN, 25, null, "cursor_prev_1");

        assertNotNull(response);
        assertEquals(1, response.data().size());
        assertEquals("18000000000000099", response.data().get(0).id());
        assertEquals("STORY", response.data().get(0).mediaProductType());
        server.verify();
    }

    @Test
    void shouldRejectInvalidApiVersion() {
        assertThrows(IllegalArgumentException.class,
                () -> new InstagramMediaClient(RestClient.create(), "bad-version"));
    }

    @Test
    void shouldRejectInvalidInstagramIdAndLimitAndCursors() {
        assertThrows(IllegalArgumentException.class,
                () -> client.fetchMedia("not-digits", ACCESS_TOKEN, 25, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.fetchMedia(IG_USER_ID, " ", 25, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.fetchMedia(IG_USER_ID, ACCESS_TOKEN, 0, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.fetchMedia(IG_USER_ID, ACCESS_TOKEN, 101, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.fetchMedia(IG_USER_ID, ACCESS_TOKEN, 25, "after_1", "before_1"));
        assertThrows(IllegalArgumentException.class,
                () -> client.fetchMedia(IG_USER_ID, ACCESS_TOKEN, 25, "bad cursor", null));
    }

    @Test
    void shouldPropagateHttpStatusCodeWithoutLeakingAccessToken() {
        String expectedUrl = "https://example.com/v25.0/" + IG_USER_ID
                + "/media?fields=id,caption,media_type,media_product_type,media_url,thumbnail_url,permalink,timestamp&limit=25";

        server.expect(requestTo(expectedUrl))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"" + ACCESS_TOKEN + "\"}}"));

        var ex = assertThrows(IllegalStateException.class,
                () -> client.fetchMedia(IG_USER_ID, ACCESS_TOKEN, 25, null, null));

        assertEquals("MEDIA_HTTP_429", ex.getMessage());
        assertFalse(ex.getMessage().contains(ACCESS_TOKEN));
        server.verify();
    }

    @Test
    void shouldHandleNetworkTimeout() {
        String expectedUrl = "https://example.com/v25.0/" + IG_USER_ID
                + "/stories?fields=id,caption,media_type,media_product_type,media_url,thumbnail_url,permalink,timestamp&limit=25";

        server.expect(requestTo(expectedUrl))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        var ex = assertThrows(IllegalStateException.class,
                () -> client.fetchStories(IG_USER_ID, ACCESS_TOKEN, 25, null, null));

        assertEquals("META_MEDIA_FETCH_FAILED", ex.getMessage());
        server.verify();
    }

    @Test
    void shouldFetchSingleMediaItemAndDownloadThumbnailFromAllowedCdnHost() {
        String expectedUrl = "https://example.com/v25.0/18000000000000001"
                + "?fields=id,caption,media_type,media_product_type,media_url,thumbnail_url,permalink,timestamp";

        server.expect(requestTo(expectedUrl))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andRespond(withSuccess("""
                        {
                          "id": "18000000000000001",
                          "media_type": "VIDEO",
                          "media_product_type": "REELS",
                          "thumbnail_url": "https://scontent.cdninstagram.com/thumb.jpg"
                        }
                        """, MediaType.APPLICATION_JSON));

        var item = client.fetchMediaItem("18000000000000001", ACCESS_TOKEN);
        assertEquals("18000000000000001", item.id());
        assertEquals("https://scontent.cdninstagram.com/thumb.jpg", item.thumbnailUrl());
        server.verify();

        RestClient.Builder cdnBuilder = RestClient.builder();
        MockRestServiceServer cdnServer = MockRestServiceServer.bindTo(cdnBuilder).build();
        InstagramMediaClient cdnTestClient = new InstagramMediaClient(
                RestClient.create(), cdnBuilder.build(), "v25.0");

        byte[] jpegBytes = new byte[]{1, 2, 3, 4};
        cdnServer.expect(requestTo("https://scontent.cdninstagram.com/thumb.jpg"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(jpegBytes, MediaType.IMAGE_JPEG));

        var payload = cdnTestClient.downloadThumbnail("https://scontent.cdninstagram.com/thumb.jpg");
        assertArrayEquals(jpegBytes, payload.data());
        assertEquals("image/jpeg", payload.contentType());
        cdnServer.verify();
    }

    @Test
    void shouldRejectDisallowedThumbnailHostOrScheme() {
        assertThrows(IllegalArgumentException.class,
                () -> client.downloadThumbnail("http://scontent.cdninstagram.com/thumb.jpg"));
        assertThrows(IllegalArgumentException.class,
                () -> client.downloadThumbnail("https://169.254.169.254/latest/meta-data"));
        assertThrows(IllegalArgumentException.class,
                () -> client.downloadThumbnail("https://evil.example.com/thumb.jpg"));
    }

    @Test
    void shouldFollowValidatedCdnRedirectAndBlockUntrustedRedirectTarget() {
        RestClient.Builder cdnBuilder = RestClient.builder();
        MockRestServiceServer cdnServer = MockRestServiceServer.bindTo(cdnBuilder).build();
        InstagramMediaClient cdnTestClient = new InstagramMediaClient(
                RestClient.create(), cdnBuilder.build(), "v25.0");

        byte[] pngBytes = new byte[]{9, 8, 7};
        cdnServer.expect(requestTo("https://lookaside.fbsbx.com/ig/media/123"))
                .andRespond(withStatus(HttpStatus.FOUND)
                        .location(java.net.URI.create("https://scontent.cdninstagram.com/final.png")));
        cdnServer.expect(requestTo("https://scontent.cdninstagram.com/final.png"))
                .andRespond(withSuccess(pngBytes, MediaType.IMAGE_PNG));

        var payload = cdnTestClient.downloadThumbnail("https://lookaside.fbsbx.com/ig/media/123");
        assertArrayEquals(pngBytes, payload.data());
        assertEquals("image/png", payload.contentType());
        cdnServer.verify();

        MockRestServiceServer badServer = MockRestServiceServer.bindTo(cdnBuilder).build();
        InstagramMediaClient badClient = new InstagramMediaClient(
                RestClient.create(), cdnBuilder.build(), "v25.0");
        badServer.expect(requestTo("https://scontent.cdninstagram.com/start"))
                .andRespond(withStatus(HttpStatus.FOUND)
                        .location(java.net.URI.create("https://evil.example.com/steal")));

        assertThrows(IllegalArgumentException.class,
                () -> badClient.downloadThumbnail("https://scontent.cdninstagram.com/start"));
        badServer.verify();
    }
}
