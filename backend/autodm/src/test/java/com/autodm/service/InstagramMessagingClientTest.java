package com.autodm.service;

import com.autodm.dto.PrivateReplyResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class InstagramMessagingClientTest {

    private static final String BASE_URL =
            "https://example.com";

    private static final String IG_ACCOUNT_ID =
            "17841400000000001";

    private static final String COMMENT_ID =
            "17900000000000001";

    private static final String ACCESS_TOKEN =
            "dummy-test-access-token";

    private static final String REPLY_MESSAGE =
            "Thanks for your interest!";

    private static final String MESSAGES_URL =
            BASE_URL + "/v25.0/"
                    + IG_ACCOUNT_ID + "/messages";

    private MockRestServiceServer server;

    private RestClient restClient;

    private InstagramMessagingClient client;

    @BeforeEach
    void setUp() {

        RestClient.Builder builder =
                RestClient.builder()
                        .baseUrl(BASE_URL);

        server = MockRestServiceServer
                .bindTo(builder)
                .build();

        restClient = builder.build();

        client = new InstagramMessagingClient(
                restClient,
                "v25.0",
                true
        );
    }


    @Test
    void shouldSendPrivateReplySuccessfully() {

        server.expect(requestTo(MESSAGES_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(
                        "Authorization",
                        "Bearer " + ACCESS_TOKEN
                ))
                .andExpect(content().contentType(
                        MediaType.APPLICATION_JSON
                ))
                .andExpect(jsonPath(
                        "$.recipient.comment_id"
                ).value(COMMENT_ID))
                .andExpect(jsonPath(
                        "$.message.text"
                ).value(REPLY_MESSAGE))
                .andRespond(withSuccess(
                        """
                        {
                            "recipient_id": "123456789",
                            "message_id": "mid.test123"
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        PrivateReplyResponse response =
                sendReply();

        assertEquals(
                "123456789",
                response.recipientId()
        );

        assertEquals(
                "mid.test123",
                response.messageId()
        );

        server.verify();
    }


    @Test
    void shouldBlockWhenMessagingDisabled() {

        var disabledClient =
                new InstagramMessagingClient(
                        restClient,
                        "v25.0",
                        false
                );

        assertFalse(
                disabledClient.isMessagingEnabled()
        );

        var exception = assertThrows(
                IllegalStateException.class,
                () -> disabledClient.sendPrivateReply(
                        IG_ACCOUNT_ID,
                        COMMENT_ID,
                        REPLY_MESSAGE,
                        ACCESS_TOKEN
                )
        );

        assertEquals(
                "Instagram messaging is disabled",
                exception.getMessage()
        );

        server.verify();
    }


    @Test
    void shouldRejectInvalidApiVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new InstagramMessagingClient(
                        restClient,
                        "invalid-version",
                        true
                )
        );
    }


    @Test
    void shouldRejectInvalidInstagramAccountId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> client.sendPrivateReply(
                        "invalid-account",
                        COMMENT_ID,
                        REPLY_MESSAGE,
                        ACCESS_TOKEN
                )
        );

        server.verify();
    }


    @Test
    void shouldRejectInvalidCommentId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> client.sendPrivateReply(
                        IG_ACCOUNT_ID,
                        "invalid-comment",
                        REPLY_MESSAGE,
                        ACCESS_TOKEN
                )
        );

        server.verify();
    }


    @Test
    void shouldRejectMissingAccessToken() {

        assertThrows(
                IllegalArgumentException.class,
                () -> client.sendPrivateReply(
                        IG_ACCOUNT_ID,
                        COMMENT_ID,
                        REPLY_MESSAGE,
                        null
                )
        );

        server.verify();
    }


    @Test
    void shouldRejectEmptyReplyMessage() {

        assertThrows(
                IllegalArgumentException.class,
                () -> client.sendPrivateReply(
                        IG_ACCOUNT_ID,
                        COMMENT_ID,
                        " ",
                        ACCESS_TOKEN
                )
        );

        server.verify();
    }


    @Test
    void shouldHandleBadRequest() {

        verifyHttpError(
                HttpStatus.BAD_REQUEST,
                "META_HTTP_400"
        );
    }


    @Test
    void shouldHandleUnauthorized() {

        verifyHttpError(
                HttpStatus.UNAUTHORIZED,
                "META_HTTP_401"
        );
    }


    @Test
    void shouldHandleForbidden() {

        verifyHttpError(
                HttpStatus.FORBIDDEN,
                "META_HTTP_403"
        );
    }


    @Test
    void shouldHandleRateLimit() {

        verifyHttpError(
                HttpStatus.TOO_MANY_REQUESTS,
                "META_HTTP_429"
        );
    }


    @Test
    void shouldHandleServerError() {

        verifyHttpError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "META_HTTP_500"
        );
    }


    @Test
    void shouldRejectMissingMessageId() {

        server.expect(requestTo(MESSAGES_URL))
                .andRespond(withSuccess(
                        """
                        {
                            "recipient_id": "123456789"
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var exception = assertThrows(
                IllegalStateException.class,
                this::sendReply
        );

        assertEquals(
                "META_INVALID_RESPONSE",
                exception.getMessage()
        );

        server.verify();
    }


    @Test
    void shouldRejectMissingRecipientId() {

        server.expect(requestTo(MESSAGES_URL))
                .andRespond(withSuccess(
                        """
                        {
                            "message_id": "mid.test123"
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var exception = assertThrows(
                IllegalStateException.class,
                this::sendReply
        );

        assertEquals(
                "META_INVALID_RESPONSE",
                exception.getMessage()
        );

        server.verify();
    }


    @Test
    void shouldRejectEmptyResponse() {

        server.expect(requestTo(MESSAGES_URL))
                .andRespond(withSuccess(
                        "",
                        MediaType.APPLICATION_JSON
                ));

        var exception = assertThrows(
                IllegalStateException.class,
                this::sendReply
        );

        assertEquals(
                "META_INVALID_RESPONSE",
                exception.getMessage()
        );

        server.verify();
    }


    @Test
    void shouldTreatTimeoutAsUnknownDelivery() {

        server.expect(requestTo(MESSAGES_URL))
                .andRespond(withException(
                        new java.net.SocketTimeoutException(
                                "Read timed out"
                        )
                ));

        var exception = assertThrows(
                IllegalStateException.class,
                this::sendReply
        );

        assertEquals(
                "META_DELIVERY_UNKNOWN",
                exception.getMessage()
        );

        server.verify();
    }


    @Test
    void shouldNotExposeSensitiveErrorDetails() {

        server.expect(requestTo(MESSAGES_URL))
                .andRespond(
                        withStatus(HttpStatus.BAD_REQUEST)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .body(
                                        """
                                        {
                                            "error": {
                                                "message":
                                                "dummy-test-access-token"
                                            }
                                        }
                                        """
                                )
                );

        var exception = assertThrows(
                IllegalStateException.class,
                this::sendReply
        );

        assertEquals(
                "META_HTTP_400",
                exception.getMessage()
        );

        assertFalse(
                exception.getMessage()
                        .contains(ACCESS_TOKEN)
        );

        assertNull(exception.getCause());

        server.verify();
    }

    private PrivateReplyResponse sendReply() {

        return client.sendPrivateReply(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                REPLY_MESSAGE,
                ACCESS_TOKEN
        );
    }

    private void verifyHttpError(
            HttpStatus status,
            String expectedError
    ) {

        server.expect(requestTo(MESSAGES_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(
                        withStatus(status)
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .body(
                                        """
                                        {
                                            "error": {
                                                "message": "Test error"
                                            }
                                        }
                                        """
                                )
                );

        var exception = assertThrows(
                IllegalStateException.class,
                this::sendReply
        );

        assertEquals(
                expectedError,
                exception.getMessage()
        );

        server.verify();
    }
}
