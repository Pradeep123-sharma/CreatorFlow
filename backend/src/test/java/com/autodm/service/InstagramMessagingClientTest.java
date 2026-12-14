package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
import com.autodm.enums.FollowerCheckStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import org.springframework.http.HttpHeaders;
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

    @Test
    void shouldSendGenericTemplateDmCardSuccessfully() {
        DmCardPayload card = new DmCardPayload(
                DmCardTemplateType.GENERIC,
                "Creator Guide",
                "Download your free PDF",
                "https://cdn.example.com/guide.png",
                "https://example.com/guide",
                List.of(new DmCardPayload.Button(
                        DmCardButtonType.WEB_URL,
                        "Download",
                        "https://example.com/guide",
                        null
                ))
        );

        server.expect(requestTo(MESSAGES_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.recipient.comment_id").value(COMMENT_ID))
                .andExpect(jsonPath("$.message.text").doesNotExist())
                .andExpect(jsonPath("$.message.attachment.type").value("template"))
                .andExpect(jsonPath("$.message.attachment.payload.template_type").value("generic"))
                .andExpect(jsonPath("$.message.attachment.payload.elements[0].title").value("Creator Guide"))
                .andExpect(jsonPath("$.message.attachment.payload.elements[0].subtitle").value("Download your free PDF"))
                .andExpect(jsonPath("$.message.attachment.payload.elements[0].image_url").value("https://cdn.example.com/guide.png"))
                .andExpect(jsonPath("$.message.attachment.payload.elements[0].default_action.url").value("https://example.com/guide"))
                .andExpect(jsonPath("$.message.attachment.payload.elements[0].buttons[0].type").value("web_url"))
                .andExpect(jsonPath("$.message.attachment.payload.elements[0].buttons[0].title").value("Download"))
                .andRespond(withSuccess(
                        """
                        {
                            "recipient_id": "123456789",
                            "message_id": "mid.card123"
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        PrivateReplyResponse response = client.sendPrivateReply(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                "Creator Guide",
                card,
                ACCESS_TOKEN
        );

        assertEquals("mid.card123", response.messageId());
        server.verify();
    }

    @Test
    void shouldSendButtonTemplateDmCardSuccessfully() {
        DmCardPayload card = new DmCardPayload(
                DmCardTemplateType.BUTTON,
                "Pick an option below",
                null,
                null,
                null,
                List.of(
                        new DmCardPayload.Button(DmCardButtonType.WEB_URL, "Visit Site", "https://example.com", null),
                        new DmCardPayload.Button(DmCardButtonType.POSTBACK, "Get Help", null, "HELP_FLOW")
                )
        );

        server.expect(requestTo(MESSAGES_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.message.attachment.payload.template_type").value("button"))
                .andExpect(jsonPath("$.message.attachment.payload.text").value("Pick an option below"))
                .andExpect(jsonPath("$.message.attachment.payload.buttons[0].type").value("web_url"))
                .andExpect(jsonPath("$.message.attachment.payload.buttons[1].type").value("postback"))
                .andExpect(jsonPath("$.message.attachment.payload.buttons[1].payload").value("HELP_FLOW"))
                .andRespond(withSuccess(
                        """
                        {
                            "recipient_id": "123456789",
                            "message_id": "mid.btn123"
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        PrivateReplyResponse response = client.sendPrivateReply(
                IG_ACCOUNT_ID,
                COMMENT_ID,
                "Pick an option below",
                card,
                ACCESS_TOKEN
        );

        assertEquals("mid.btn123", response.messageId());
        server.verify();
    }

    @Test
    void shouldRejectUnsafeDmCardUrlsAndInvalidButtonCounts() {
        assertThrows(IllegalArgumentException.class, () -> new DmCardPayload(
                DmCardTemplateType.GENERIC,
                "Unsafe Card",
                null,
                "javascript:alert(1)",
                null,
                List.of()
        ));

        assertThrows(IllegalArgumentException.class, () -> new DmCardPayload(
                DmCardTemplateType.BUTTON,
                "No buttons",
                null,
                null,
                null,
                List.of()
        ));

        assertThrows(IllegalArgumentException.class, () -> new DmCardPayload.Button(
                DmCardButtonType.WEB_URL,
                "Bad Link",
                "https://user:pass@example.com",
                null
        ));
    }

    @Test
    void shouldPostPublicCommentReplySuccessfully() {
        String repliesUrl = "https://example.com/v25.0/" + COMMENT_ID + "/replies";
        server.expect(requestTo(repliesUrl))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("Check your DM!"))
                .andRespond(withSuccess("{\"id\":\"17900000000000999\"}", MediaType.APPLICATION_JSON));

        client.postPublicCommentReply(COMMENT_ID, "Check your DM!", ACCESS_TOKEN);
        server.verify();
    }

    @Test
    void shouldCheckFollowerStatusSuccessfully() {
        String userId = "123456789";
        String profileUrl = BASE_URL + "/v25.0/" + userId + "?fields=id,is_user_follow_business";

        server.expect(requestTo(profileUrl))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS_TOKEN))
                .andRespond(withSuccess(
                        "{\"id\":\"123456789\",\"is_user_follow_business\":true}",
                        MediaType.APPLICATION_JSON
                ));
        assertEquals(FollowerCheckStatus.FOLLOWING, client.checkFollowerStatus(userId, ACCESS_TOKEN));
        server.verify();
        server.reset();

        server.expect(requestTo(profileUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"id\":\"123456789\",\"is_user_follow_business\":false}",
                        MediaType.APPLICATION_JSON
                ));
        assertEquals(FollowerCheckStatus.NOT_FOLLOWING, client.checkFollowerStatus(userId, ACCESS_TOKEN));
        server.verify();
        server.reset();

        server.expect(requestTo(profileUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withBadRequest());
        assertEquals(FollowerCheckStatus.UNKNOWN, client.checkFollowerStatus(userId, ACCESS_TOKEN));
        server.verify();
    }

    @Test
    void shouldSendDirectMessageToUserIdSuccessfully() {
        DmCardPayload card = new DmCardPayload(
                DmCardTemplateType.BUTTON,
                "Thanks for following! Here is your link:",
                null,
                null,
                null,
                List.of(new DmCardPayload.Button(DmCardButtonType.WEB_URL, "Open Link", "https://example.com/resource", null))
        );

        server.expect(requestTo(MESSAGES_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.recipient.id").value("123456789"))
                .andExpect(jsonPath("$.recipient.comment_id").doesNotExist())
                .andExpect(jsonPath("$.message.attachment.payload.template_type").value("button"))
                .andRespond(withSuccess(
                        "{\"recipient_id\":\"123456789\",\"message_id\":\"mid.dm999\"}",
                        MediaType.APPLICATION_JSON
                ));

        PrivateReplyResponse response = client.sendDirectMessage(
                IG_ACCOUNT_ID,
                "123456789",
                "Thanks for following! Here is your link:",
                card,
                ACCESS_TOKEN
        );

        assertEquals("mid.dm999", response.messageId());
        server.verify();
    }
}
