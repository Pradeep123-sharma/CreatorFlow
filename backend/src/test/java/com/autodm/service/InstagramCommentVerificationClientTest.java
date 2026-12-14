package com.autodm.service;

import com.autodm.dto.InstagramCommentResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class InstagramCommentVerificationClientTest {

    private static final String COMMENT_ID =
            "17900000000000001";

    private static final String MEDIA_ID =
            "18000000000000001";

    private static final String AUTHOR_ID =
            "123456789";

    private static final String ACCESS_TOKEN =
            "dummy-test-access-token";

    private MockRestServiceServer server;

    private InstagramCommentVerificationClient client;

    @BeforeEach
    void setUp() {

        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://example.com");

        server = MockRestServiceServer
                .bindTo(builder)
                .build();

        client = new InstagramCommentVerificationClient(
                builder.build(),
                "v25.0"
        );
    }


    @Test
    void shouldFetchCommentSuccessfully() {

        expectCommentRequest(validResponse());

        var comment = client.fetchComment(
                COMMENT_ID,
                ACCESS_TOKEN
        );

        assertEquals(COMMENT_ID, comment.id());

        assertEquals(MEDIA_ID, comment.media().id());

        assertEquals(AUTHOR_ID, comment.from().id());

        assertEquals(
                "test_user",
                comment.from().username()
        );

        assertEquals(
                Instant.parse("2026-12-03T10:30:00Z"),
                client.extractCreationTime(comment)
        );

        server.verify();
    }


    @Test
    void shouldParseUtcTimestamp() {

        assertTimestamp(
                "2026-12-03T10:30:00Z",
                "2026-12-03T10:30:00Z"
        );
    }


    @Test
    void shouldParseCompactTimezoneOffset() {

        assertTimestamp(
                "2026-12-03T10:30:00+0000",
                "2026-12-03T10:30:00Z"
        );
    }


    @Test
    void shouldParsePositiveTimezoneOffset() {

        assertTimestamp(
                "2026-12-03T16:00:00+0530",
                "2026-12-03T10:30:00Z"
        );
    }


    @Test
    void shouldParseNegativeTimezoneOffset() {

        assertTimestamp(
                "2026-12-03T05:30:00-0500",
                "2026-12-03T10:30:00Z"
        );
    }


    @Test
    void shouldRejectInvalidApiVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new InstagramCommentVerificationClient(
                        RestClient.create(),
                        "invalid-version"
                )
        );
    }


    @Test
    void shouldRejectNullCommentId() {

        assertInvalidRequest(
                null,
                ACCESS_TOKEN,
                "INVALID_COMMENT_ID"
        );
    }


    @Test
    void shouldRejectInvalidCommentId() {

        assertInvalidRequest(
                "../invalid",
                ACCESS_TOKEN,
                "INVALID_COMMENT_ID"
        );
    }


    @Test
    void shouldRejectMissingAccessToken() {

        assertInvalidRequest(
                COMMENT_ID,
                null,
                "ACCESS_TOKEN_REQUIRED"
        );
    }


    @Test
    void shouldRejectBlankAccessToken() {

        assertInvalidRequest(
                COMMENT_ID,
                " ",
                "ACCESS_TOKEN_REQUIRED"
        );
    }


    @Test
    void shouldRejectCommentIdMismatch() {

        expectCommentRequest(
                validResponse().replace(
                        COMMENT_ID,
                        "999999999"
                )
        );

        assertFetchRejected("COMMENT_ID_MISMATCH");
    }


    @Test
    void shouldRejectMissingMedia() {

        expectCommentRequest("""
                {
                    "id": "%s",
                    "timestamp": "2026-12-03T10:30:00Z",
                    "from": {
                        "id": "%s"
                    }
                }
                """.formatted(COMMENT_ID, AUTHOR_ID));

        assertFetchRejected("COMMENT_MEDIA_REQUIRED");
    }


    @Test
    void shouldRejectMissingMediaId() {

        expectCommentRequest("""
                {
                    "id": "%s",
                    "timestamp": "2026-12-03T10:30:00Z",
                    "media": {},
                    "from": {
                        "id": "%s"
                    }
                }
                """.formatted(COMMENT_ID, AUTHOR_ID));

        assertFetchRejected("COMMENT_MEDIA_REQUIRED");
    }


    @Test
    void shouldRejectMissingAuthor() {

        expectCommentRequest("""
                {
                    "id": "%s",
                    "timestamp": "2026-12-03T10:30:00Z",
                    "media": {
                        "id": "%s"
                    }
                }
                """.formatted(COMMENT_ID, MEDIA_ID));

        assertFetchRejected("COMMENT_AUTHOR_REQUIRED");
    }


    @Test
    void shouldRejectMissingAuthorId() {

        expectCommentRequest("""
                {
                    "id": "%s",
                    "timestamp": "2026-12-03T10:30:00Z",
                    "media": {
                        "id": "%s"
                    },
                    "from": {}
                }
                """.formatted(COMMENT_ID, MEDIA_ID));

        assertFetchRejected("COMMENT_AUTHOR_REQUIRED");
    }


    @Test
    void shouldRejectMissingTimestamp() {

        expectCommentRequest("""
                {
                    "id": "%s",
                    "media": {
                        "id": "%s"
                    },
                    "from": {
                        "id": "%s"
                    }
                }
                """.formatted(
                COMMENT_ID,
                MEDIA_ID,
                AUTHOR_ID
        ));

        assertFetchRejected(
                "COMMENT_TIMESTAMP_REQUIRED"
        );
    }


    @Test
    void shouldRejectInvalidTimestamp() {

        expectCommentRequest(
                validResponse().replace(
                        "2026-12-03T10:30:00+0000",
                        "invalid-timestamp"
                )
        );

        assertFetchRejected(
                "INVALID_COMMENT_TIMESTAMP"
        );
    }


    @Test
    void shouldRejectEmptyResponse() {

        server.expect(requestTo(expectedUrl()))
                .andRespond(withNoContent());

        assertFetchRejected(
                "COMMENT_RESPONSE_REQUIRED"
        );
    }


    @Test
    void shouldRejectMalformedJson() {

        expectCommentRequest("{invalid-json");

        assertFetchRejected(
                "COMMENT_VERIFICATION_FAILED"
        );
    }


    @Test
    void shouldHandleBadRequest() {

        assertHttpError(HttpStatus.BAD_REQUEST);
    }


    @Test
    void shouldHandleUnauthorized() {

        assertHttpError(HttpStatus.UNAUTHORIZED);
    }


    @Test
    void shouldHandleForbidden() {

        assertHttpError(HttpStatus.FORBIDDEN);
    }


    @Test
    void shouldHandleCommentNotFound() {

        assertHttpError(HttpStatus.NOT_FOUND);
    }


    @Test
    void shouldHandleRateLimit() {

        assertHttpError(
                HttpStatus.TOO_MANY_REQUESTS
        );
    }


    @Test
    void shouldHandleServerError() {

        assertHttpError(
                HttpStatus.INTERNAL_SERVER_ERROR
        );
    }


    @Test
    void shouldHandleNetworkTimeout() {

        server.expect(requestTo(expectedUrl()))
                .andRespond(
                        withException(
                                new SocketTimeoutException(
                                        "Read timed out"
                                )
                        )
                );

        assertFetchRejected(
                "COMMENT_VERIFICATION_FAILED"
        );
    }


    @Test
    void shouldNotExposeSensitiveErrorDetails() {

        server.expect(requestTo(expectedUrl()))
                .andRespond(
                        withStatus(HttpStatus.BAD_REQUEST)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .body("""
                                        {
                                            "error": {
                                                "message":
                                                    "%s"
                                            }
                                        }
                                        """.formatted(
                                        ACCESS_TOKEN
                                ))
                );

        var exception = assertThrows(
                IllegalStateException.class,
                () -> client.fetchComment(
                        COMMENT_ID,
                        ACCESS_TOKEN
                )
        );

        assertEquals(
                "COMMENT_HTTP_400",
                exception.getMessage()
        );

        assertFalse(
                exception.getMessage()
                        .contains(ACCESS_TOKEN)
        );

        assertNull(exception.getCause());

        server.verify();
    }

    private void expectCommentRequest(String body) {

        server.expect(requestTo(expectedUrl()))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + ACCESS_TOKEN
                ))
                .andExpect(header(
                        HttpHeaders.ACCEPT,
                        MediaType.APPLICATION_JSON_VALUE
                ))
                .andRespond(
                        withSuccess(
                                body,
                                MediaType.APPLICATION_JSON
                        )
                );
    }

    private String expectedUrl() {

        return "https://example.com/v25.0/"
                + COMMENT_ID
                + "?fields=id,timestamp,media,from";
    }

    private String validResponse() {

        return """
                {
                    "id": "%s",
                    "timestamp": "2026-12-03T10:30:00+0000",
                    "media": {
                        "id": "%s"
                    },
                    "from": {
                        "id": "%s",
                        "username": "test_user"
                    }
                }
                """.formatted(
                COMMENT_ID,
                MEDIA_ID,
                AUTHOR_ID
        );
    }

    private void assertTimestamp(
            String timestamp,
            String expected
    ) {

        var comment = new InstagramCommentResponse(
                COMMENT_ID,
                timestamp,
                new InstagramCommentResponse.Media(
                        MEDIA_ID
                ),
                new InstagramCommentResponse.Author(
                        AUTHOR_ID,
                        "test_user"
                )
        );

        assertEquals(
                Instant.parse(expected),
                client.extractCreationTime(comment)
        );
    }

    private void assertInvalidRequest(
            String commentId,
            String accessToken,
            String expectedReason
    ) {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> client.fetchComment(
                        commentId,
                        accessToken
                )
        );

        assertEquals(
                expectedReason,
                exception.getMessage()
        );

        server.verify();
    }

    private void assertFetchRejected(
            String expectedReason
    ) {

        var exception = assertThrows(
                IllegalStateException.class,
                () -> client.fetchComment(
                        COMMENT_ID,
                        ACCESS_TOKEN
                )
        );

        assertEquals(
                expectedReason,
                exception.getMessage()
        );

        server.verify();
    }

    private void assertHttpError(HttpStatus status) {

        server.expect(requestTo(expectedUrl()))
                .andRespond(
                        withStatus(status)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .body("""
                                        {
                                            "error": {
                                                "message": "Test error"
                                            }
                                        }
                                        """)
                );

        assertFetchRejected(
                "COMMENT_HTTP_" + status.value()
        );
    }
}
