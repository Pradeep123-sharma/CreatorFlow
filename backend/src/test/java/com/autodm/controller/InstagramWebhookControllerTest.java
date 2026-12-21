package com.autodm.controller;

import com.autodm.entity.User;
import com.autodm.repository.UserRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.service.InstagramAccountService;
import com.autodm.enums.WebhookEventStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.web.context.WebApplicationContext;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.Filter;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InstagramWebhookControllerTest {

    private static final String PATH =
            "/api/webhooks/instagram";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private InstagramWebhookEventRepository eventRepository;

    @Autowired
    private InstagramAccountService accountService;

    @Value("${meta.app-secret}")
    private String appSecret;

    @Value("${meta.webhook.verify-token}")
    private String verifyToken;

    @Value("${meta.webhook.max-payload-bytes:1048576}")
    private int maxPayloadBytes;

    private MockMvc mockMvc;

    private String igUserId;
    private String commentId;

    @BeforeEach
    void setUp() throws SQLException {
        com.autodm.TestDatabaseGuard.assertTestDatabase(dataSource);

        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        String uniqueId = UUID.randomUUID().toString();

        String email =
                "webhook-http-" + uniqueId + "@example.com";

        igUserId = Long.toUnsignedString(UUID.randomUUID().getMostSignificantBits());

        commentId = "comment-" + uniqueId;

        User user = new User();

        user.setEmail(email);
        user.setPasswordHash("unused-test-password");

        userRepository.saveAndFlush(user);

        accountService.saveAccount(
                email,
                igUserId,
                "webhook_http_test",
                "dummy_test_access_token",
                null
        );

        accountRepository.flush();
    }

    private String signPayload(byte[] payload)
            throws Exception {

        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(
                appSecret.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        ));

        return "sha256=" + HexFormat.of()
                .formatHex(mac.doFinal(payload));
    }

    private byte[] createPayload(String accountId) {

        String payload = """
                {
                    "object": "instagram",
                    "entry": [
                        {
                            "id": "%s",
                            "time": 1796277600,
                            "changes": [
                                {
                                    "field": "comments",
                                    "value": {
                                        "id": "%s",
                                        "text": "LINK",
                                        "from": {
                                            "id": "test_user",
                                            "username": "test_commenter"
                                        },
                                        "media": {
                                            "id": "test_media"
                                        }
                                    }
                                }
                            ]
                        }
                    ]
                }
                """.formatted(accountId, commentId);

        return payload.getBytes(StandardCharsets.UTF_8);
    }

    private long countTestEvents() {

        return eventRepository.findAll()
                .stream()
                .filter(event ->
                        commentId.equals(event.getCommentId())
                )
                .count();
    }

    @Test
    void shouldVerifyWebhookSuccessfully()
            throws Exception {

        mockMvc.perform(
                        get(PATH)
                                .servletPath(PATH)
                                .param("hub.mode", "subscribe")
                                .param("hub.verify_token", verifyToken)
                                .param("hub.challenge", "123456")
                )
                .andExpect(status().isOk())
                .andExpect(content().string("123456"))
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.TEXT_PLAIN
                ));
    }

    @Test
    void shouldRejectInvalidVerificationToken()
            throws Exception {

        mockMvc.perform(
                        get(PATH)
                                .servletPath(PATH)
                                .param("hub.mode", "subscribe")
                                .param("hub.verify_token", "wrong-token")
                                .param("hub.challenge", "123456")
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectMissingVerificationParameters()
            throws Exception {

        mockMvc.perform(
                        get(PATH)
                                .servletPath(PATH)
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectInvalidVerificationMode()
            throws Exception {

        mockMvc.perform(
                        get(PATH)
                                .servletPath(PATH)
                                .param("hub.mode", "invalid")
                                .param("hub.verify_token", verifyToken)
                                .param("hub.challenge", "123456")
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateSignedStoryRepliesAreStoredOnceForTheRecipient() throws Exception {
        byte[] payload = """
                {"object":"instagram","entry":[{"id":"%s","messaging":[
                  {"sender":{"id":"222"},"recipient":{"id":"%s"},"timestamp":1800000000000,
                   "message":{"mid":"story.mid","text":"LINK","reply_to":{"story":{"id":"333"}}}}
                ]}]}
                """.formatted(igUserId, igUserId).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post(PATH).servletPath(PATH).contentType(MediaType.APPLICATION_JSON)
                            .header("X-Hub-Signature-256", signPayload(payload)).content(payload))
                    .andExpect(status().isOk());
        }
        var rows = eventRepository.findAll().stream().filter(e -> igUserId.equals(e.getIgAccountId())).toList();
        assertEquals(1, rows.size());
        assertEquals("333", rows.getFirst().getMediaId());
        assertEquals("222", rows.getFirst().getCommenterId());
        assertTrue(rows.getFirst().getCommentId().startsWith("story:"));
    }

    @Test
    void shouldAcceptSignedWebhookWithoutLoginOrCsrf()
            throws Exception {

        byte[] payload = createPayload(igUserId);

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(
                                        "X-Hub-Signature-256",
                                        signPayload(payload)
                                )
                                .content(payload)
                )
                .andExpect(status().isOk())
                .andExpect(content().string("EVENT_RECEIVED"));

        assertEquals(1L, countTestEvents());

        var event = eventRepository.findAll()
                .stream()
                .filter(item ->
                        commentId.equals(item.getCommentId())
                )
                .findFirst()
                .orElseThrow();

        assertEquals(igUserId, event.getIgAccountId());

        assertEquals("LINK", event.getCommentText());

        assertEquals(
                WebhookEventStatus.PENDING,
                event.getStatus()
        );

        assertEquals(0, event.getRetryCount());
    }

    @Test
    void shouldRejectInvalidSignature()
            throws Exception {

        byte[] payload = createPayload(igUserId);

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(
                                        "X-Hub-Signature-256",
                                        "sha256=" + "0".repeat(64)
                                )
                                .content(payload)
                )
                .andExpect(status().isForbidden());

        assertEquals(0L, countTestEvents());
    }

    @Test
    void shouldRejectMissingSignature()
            throws Exception {

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createPayload(igUserId))
                )
                .andExpect(status().isForbidden());

        assertEquals(0L, countTestEvents());
    }

    @Test
    void shouldRejectSignedInvalidJson()
            throws Exception {

        byte[] payload = "{invalid-json"
                .getBytes(StandardCharsets.UTF_8);

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(
                                        "X-Hub-Signature-256",
                                        signPayload(payload)
                                )
                                .content(payload)
                )
                .andExpect(status().isBadRequest());

        assertEquals(0L, countTestEvents());
    }

    @Test
    void shouldRejectTamperedPayload()
            throws Exception {

        byte[] original = createPayload(igUserId);

        String signature = signPayload(original);

        byte[] modified = new String(
                original,
                StandardCharsets.UTF_8
        ).replace("LINK", "CHANGED")
                .getBytes(StandardCharsets.UTF_8);

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(
                                        "X-Hub-Signature-256",
                                        signature
                                )
                                .content(modified)
                )
                .andExpect(status().isForbidden());

        assertEquals(0L, countTestEvents());
    }

    @Test
    void shouldRejectOversizedWebhookPayload()
            throws Exception {

        byte[] payload = new byte[maxPayloadBytes + 1];

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(
                                        "X-Hub-Signature-256",
                                        signPayload(payload)
                                )
                                .content(payload)
                )
                .andExpect(status().is(413))
                .andExpect(content().string(
                        "Webhook payload too large"
                ));

        assertEquals(0L, countTestEvents());
    }

    @Test
    void shouldPreventDuplicateWebhookDelivery()
            throws Exception {

        byte[] payload = createPayload(igUserId);

        String signature = signPayload(payload);

        for (int i = 0; i < 3; i++) {

            mockMvc.perform(
                            post(PATH)
                                    .servletPath(PATH)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .header(
                                            "X-Hub-Signature-256",
                                            signature
                                    )
                                    .content(payload)
                    )
                    .andExpect(status().isOk())
                    .andExpect(content().string("EVENT_RECEIVED"));
        }

        assertEquals(1L, countTestEvents());
    }

    @Test
    void shouldIgnoreUnknownInstagramAccount()
            throws Exception {

        byte[] payload = createPayload(
                "unknown-" + UUID.randomUUID()
        );

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(
                                        "X-Hub-Signature-256",
                                        signPayload(payload)
                                )
                                .content(payload)
                )
                .andExpect(status().isOk())
                .andExpect(content().string("EVENT_RECEIVED"));

        assertEquals(0L, countTestEvents());
    }

    @Test
    void shouldAcceptEmptyInstagramEntryList()
            throws Exception {

        byte[] payload = """
                {
                    "object": "instagram",
                    "entry": []
                }
                """.getBytes(StandardCharsets.UTF_8);

        mockMvc.perform(
                        post(PATH)
                                .servletPath(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .header(
                                        "X-Hub-Signature-256",
                                        signPayload(payload)
                                )
                                .content(payload)
                )
                .andExpect(status().isOk())
                .andExpect(content().string("EVENT_RECEIVED"));

        assertEquals(0L, countTestEvents());
    }

    @Test
    void shouldKeepOtherEndpointsProtected()
            throws Exception {

        mockMvc.perform(
                        get("/api/instagram/status")
                                .servletPath("/api/instagram/status")
                )
                .andExpect(status().is3xxRedirection());
    }
}
