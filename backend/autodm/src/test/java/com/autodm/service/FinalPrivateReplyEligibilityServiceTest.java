package com.autodm.service;

import com.autodm.dto.InstagramCommentResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FinalPrivateReplyEligibilityServiceTest {

    private static final String IG_ACCOUNT_ID =
            "17841400000000001";

    private static final String COMMENT_ID =
            "17900000000000001";

    private static final String MEDIA_ID =
            "18000000000000001";

    private static final String COMMENTER_ID =
            "123456789";

    private static final String ACCESS_TOKEN =
            "dummy-test-access-token";

    private InstagramCommentVerificationClient
            verificationClient;

    private FinalPrivateReplyEligibilityService service;

    @BeforeEach
    void setUp() {

        verificationClient =
                mock(InstagramCommentVerificationClient.class);

        service = new FinalPrivateReplyEligibilityService(
                verificationClient
        );
    }


    @Test
    void shouldAllowValidComment() {

        mockValidComment(
                Instant.now().minusSeconds(60)
        );

        var result = service.evaluate(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN
        );

        assertTrue(result.eligible());

        assertEquals("ELIGIBLE", result.reason());

        verify(verificationClient).fetchComment(
                COMMENT_ID,
                ACCESS_TOKEN
        );
    }


    @Test
    void shouldRejectMissingInstagramAccountId() {

        assertInvalidInput(
                null,
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN,
                "INVALID_INSTAGRAM_ACCOUNT_ID"
        );
    }


    @Test
    void shouldRejectInvalidInstagramAccountId() {

        assertInvalidInput(
                "invalid",
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN,
                "INVALID_INSTAGRAM_ACCOUNT_ID"
        );
    }


    @Test
    void shouldRejectMissingCommentId() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                null,
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN,
                "INVALID_COMMENT_ID"
        );
    }


    @Test
    void shouldRejectInvalidCommentId() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                "../invalid",
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN,
                "INVALID_COMMENT_ID"
        );
    }


    @Test
    void shouldRejectMissingMediaId() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                null,
                COMMENTER_ID,
                ACCESS_TOKEN,
                "INVALID_MEDIA_ID"
        );
    }


    @Test
    void shouldRejectInvalidMediaId() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                "invalid",
                COMMENTER_ID,
                ACCESS_TOKEN,
                "INVALID_MEDIA_ID"
        );
    }


    @Test
    void shouldRejectMissingCommenterId() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                null,
                ACCESS_TOKEN,
                "INVALID_COMMENTER_ID"
        );
    }


    @Test
    void shouldRejectInvalidCommenterId() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                "invalid",
                ACCESS_TOKEN,
                "INVALID_COMMENTER_ID"
        );
    }


    @Test
    void shouldRejectMissingAccessToken() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                null,
                "ACCESS_TOKEN_REQUIRED"
        );
    }


    @Test
    void shouldRejectBlankAccessToken() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                " ",
                "ACCESS_TOKEN_REQUIRED"
        );
    }


    @Test
    void shouldRejectSelfComment() {

        assertInvalidInput(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                IG_ACCOUNT_ID,
                ACCESS_TOKEN,
                "SELF_COMMENT"
        );
    }


    @Test
    void shouldRejectCommentIdMismatch() {

        mockComment(
                "999999999",
                MEDIA_ID,
                COMMENTER_ID,
                Instant.now().minusSeconds(60)
        );

        assertRejected("COMMENT_ID_MISMATCH");
    }


    @Test
    void shouldRejectMediaIdMismatch() {

        mockComment(
                COMMENT_ID,
                "999999999",
                COMMENTER_ID,
                Instant.now().minusSeconds(60)
        );

        assertRejected("COMMENT_MEDIA_MISMATCH");
    }


    @Test
    void shouldRejectAuthorIdMismatch() {

        mockComment(
                COMMENT_ID,
                MEDIA_ID,
                "999999999",
                Instant.now().minusSeconds(60)
        );

        assertRejected("COMMENT_AUTHOR_MISMATCH");
    }


    @Test
    void shouldRejectMissingMediaObject() {

        Instant timestamp =
                Instant.now().minusSeconds(60);

        var comment = new InstagramCommentResponse(
                COMMENT_ID,
                timestamp.toString(),
                null,
                new InstagramCommentResponse.Author(
                        COMMENTER_ID,
                        "test_user"
                )
        );

        mockResponse(comment, timestamp);

        assertRejected("COMMENT_MEDIA_MISMATCH");
    }


    @Test
    void shouldRejectMissingAuthorObject() {

        Instant timestamp =
                Instant.now().minusSeconds(60);

        var comment = new InstagramCommentResponse(
                COMMENT_ID,
                timestamp.toString(),
                new InstagramCommentResponse.Media(
                        MEDIA_ID
                ),
                null
        );

        mockResponse(comment, timestamp);

        assertRejected("COMMENT_AUTHOR_MISMATCH");
    }


    @Test
    void shouldRejectFutureCommentTimestamp() {

        mockValidComment(
                Instant.now().plusSeconds(3600)
        );

        assertRejected("FUTURE_COMMENT_TIMESTAMP");
    }


    @Test
    void shouldRejectExpiredPrivateReplyWindow() {

        mockValidComment(
                Instant.now().minus(Duration.ofDays(8))
        );

        assertRejected("PRIVATE_REPLY_WINDOW_EXPIRED");
    }


    @Test
    void shouldRejectCommentAtSevenDayBoundary() {

        mockValidComment(
                Instant.now().minus(Duration.ofDays(7))
        );

        assertRejected("PRIVATE_REPLY_WINDOW_EXPIRED");
    }


    @Test
    void shouldAllowCommentWithinReplyWindow() {

        mockValidComment(
                Instant.now().minus(Duration.ofDays(6))
        );

        var result = service.evaluate(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN
        );

        assertTrue(result.eligible());

        assertEquals("ELIGIBLE", result.reason());
    }


    @Test
    void shouldRejectMetaApiFailure() {

        when(verificationClient.fetchComment(
                COMMENT_ID,
                ACCESS_TOKEN
        )).thenThrow(
                new IllegalStateException(
                        "COMMENT_HTTP_403"
                )
        );

        assertRejected(
                "META_COMMENT_VERIFICATION_FAILED"
        );

        verify(verificationClient, never())
                .extractCreationTime(
                        nullable(InstagramCommentResponse.class)
                );
    }


    @Test
    void shouldRejectTimestampParsingFailure() {

        var comment = mockValidComment(
                Instant.now().minusSeconds(60)
        );

        when(verificationClient.extractCreationTime(
                comment
        )).thenThrow(
                new IllegalStateException(
                        "INVALID_COMMENT_TIMESTAMP"
                )
        );

        assertRejected(
                "META_COMMENT_VERIFICATION_FAILED"
        );
    }


    @Test
    void shouldRejectNullCreationTimestamp() {

        var comment = mockValidComment(
                Instant.now().minusSeconds(60)
        );

        when(verificationClient.extractCreationTime(
                comment
        )).thenReturn(null);

        assertRejected("COMMENT_TIMESTAMP_REQUIRED");
    }


    @Test
    void shouldNotExposeSensitiveErrorDetails() {

        when(verificationClient.fetchComment(
                COMMENT_ID,
                ACCESS_TOKEN
        )).thenThrow(
                new IllegalStateException(
                        "Sensitive error: " + ACCESS_TOKEN
                )
        );

        var result = service.evaluate(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN
        );

        assertFalse(result.eligible());

        assertEquals(
                "META_COMMENT_VERIFICATION_FAILED",
                result.reason()
        );

        assertFalse(
                result.reason().contains(ACCESS_TOKEN)
        );
    }

    @Test
    void shouldPreserveSanitizedMetaHttpErrorCodesForRetryClassification() {
        when(verificationClient.fetchComment(COMMENT_ID, ACCESS_TOKEN))
                .thenThrow(new IllegalStateException("COMMENT_HTTP_429"));

        var result = service.evaluate(
                IG_ACCOUNT_ID, COMMENT_ID, MEDIA_ID, COMMENTER_ID, ACCESS_TOKEN);

        assertFalse(result.eligible());
        assertEquals("COMMENT_HTTP_429", result.reason());
    }

    private InstagramCommentResponse mockValidComment(
            Instant timestamp
    ) {

        return mockComment(
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                timestamp
        );
    }

    private InstagramCommentResponse mockComment(
            String commentId,
            String mediaId,
            String authorId,
            Instant timestamp
    ) {

        var comment = new InstagramCommentResponse(
                commentId,
                timestamp.toString(),
                new InstagramCommentResponse.Media(
                        mediaId
                ),
                new InstagramCommentResponse.Author(
                        authorId,
                        "test_user"
                )
        );

        mockResponse(comment, timestamp);

        return comment;
    }

    private void mockResponse(
            InstagramCommentResponse comment,
            Instant timestamp
    ) {

        when(verificationClient.fetchComment(
                COMMENT_ID,
                ACCESS_TOKEN
        )).thenReturn(comment);

        when(verificationClient.extractCreationTime(
                comment
        )).thenReturn(timestamp);
    }

    private void assertRejected(
            String expectedReason
    ) {

        var result = service.evaluate(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                MEDIA_ID,
                COMMENTER_ID,
                ACCESS_TOKEN
        );

        assertFalse(result.eligible());

        assertEquals(
                expectedReason,
                result.reason()
        );
    }

    private void assertInvalidInput(
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String accessToken,
            String expectedReason
    ) {

        var result = service.evaluate(
                igAccountId,
                commentId,
                mediaId,
                commenterId,
                accessToken
        );

        assertFalse(result.eligible());

        assertEquals(
                expectedReason,
                result.reason()
        );

        verifyNoInteractions(verificationClient);
    }
}
