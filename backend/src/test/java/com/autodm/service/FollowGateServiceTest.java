package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.InstagramMessageEvent;
import com.autodm.dto.InstagramPostbackEvent;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.FollowGateSession;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.MessageDelivery;
import com.autodm.entity.User;
import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
import com.autodm.enums.FollowGateStatus;
import com.autodm.enums.FollowerCheckStatus;
import com.autodm.repository.FollowGateSessionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FollowGateServiceTest {

    private static final String IG_ACCOUNT_ID = "17841400000000001";
    private static final String SENDER_ID = "999888777";
    private static final String ACCESS_TOKEN = "dummy-test-token";
    private static final String GATE_TOKEN = "gate123token";

    private FollowGateSessionRepository sessionRepository;
    private InstagramMessagingClient messagingClient;
    private InstagramAccessTokenService accessTokenService;
    private MessageDeliveryStatusService statusService;
    private EntityManager entityManager;
    private FollowGateService service;
    private JsonMapper objectMapper;
    private EntitlementService entitlements;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(FollowGateSessionRepository.class);
        when(sessionRepository.claimEvent(eq(IG_ACCOUNT_ID), anyString())).thenReturn(1);
        messagingClient = mock(InstagramMessagingClient.class);
        accessTokenService = mock(InstagramAccessTokenService.class);
        statusService = mock(MessageDeliveryStatusService.class);
        entityManager = mock(EntityManager.class);
        objectMapper = JsonMapper.builder().build();

        entitlements = mock(EntitlementService.class);
        when(entitlements.hasFeature(eq(1L), anyString())).thenReturn(EntitlementResult.available(true));
        service = new FollowGateService(
                sessionRepository,
                messagingClient,
                accessTokenService,
                statusService,
                entityManager,
                objectMapper, null, entitlements
        );
    }

    @Test
    void shouldBuildFollowGateCardWithFollowUrlButtonAndDonePostbackButton() {
        DmCardPayload card = service.buildFollowGateCard("abhay", null, GATE_TOKEN, false);

        assertEquals(DmCardTemplateType.BUTTON, card.templateType());
        assertEquals("Follow first to unlock 👇", card.title());
        assertEquals(2, card.buttons().size());

        DmCardPayload.Button followBtn = card.buttons().get(0);
        assertEquals(DmCardButtonType.WEB_URL, followBtn.buttonType());
        assertEquals("Follow", followBtn.title());
        assertEquals("https://www.instagram.com/abhay/", followBtn.url());

        DmCardPayload.Button doneBtn = card.buttons().get(1);
        assertEquals(DmCardButtonType.POSTBACK, doneBtn.buttonType());
        assertEquals("I Followed", doneBtn.title());
        assertEquals("FOLLOW_GATE:" + GATE_TOKEN, doneBtn.payload());
    }

    @Test
    void shouldUseCustomMessageWithCleanFollowButton() {
        DmCardPayload card = service.buildFollowGateCard(
                "very_long_creator_handle",
                "Follow first!",
                "Tap Follow ➕",
                "Done, Send Link!",
                GATE_TOKEN,
                false
        );

        assertEquals("Follow first!", card.title());
        assertEquals("Tap Follow ➕", card.buttons().get(0).title());
        assertEquals("https://www.instagram.com/very_long_creator_handle/", card.buttons().get(0).url());
        assertEquals("Done, Send Link!", card.buttons().get(1).title());
    }

    @Test
    void shouldUnlockAndSendDmCardWhenUserFollowsOnRecheck() throws Exception {
        DmCardPayload rewardCard = new DmCardPayload(
                DmCardTemplateType.GENERIC,
                "Creator Guide",
                "Here is your link",
                null,
                "https://example.com/guide",
                List.of(new DmCardPayload.Button(DmCardButtonType.WEB_URL, "Open Guide", "https://example.com/guide", null))
        );

        FollowGateSession session = createSession(
                FollowGateStatus.PENDING_FOLLOW,
                "Creator Guide",
                objectMapper.writeValueAsString(rewardCard)
        );
        when(sessionRepository.findByGateToken(GATE_TOKEN)).thenReturn(Optional.of(session));
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(messagingClient.checkFollowerStatus(SENDER_ID, ACCESS_TOKEN))
                .thenReturn(FollowerCheckStatus.FOLLOWING);

        PrivateReplyResponse unlockResponse = new PrivateReplyResponse(SENDER_ID, "mid.unlocked1");
        when(messagingClient.sendDirectMessage(
                eq(IG_ACCOUNT_ID),
                eq(SENDER_ID),
                eq("Creator Guide"),
                eq(rewardCard),
                eq(ACCESS_TOKEN)
        )).thenReturn(unlockResponse);

        String outcome = service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID,
                SENDER_ID,
                IG_ACCOUNT_ID,
                "FOLLOW_GATE:" + GATE_TOKEN,
                "Done ✅",
                "mid.pb1",
                1796277600L
        ));

        assertEquals("UNLOCKED", outcome);
        assertEquals(FollowGateStatus.UNLOCKED, session.getStatus());
        assertEquals(1, session.getCheckAttempts());
        assertNotNull(session.getUnlockedAt());
        verify(statusService).markUnlockedSent(10L, unlockResponse);
        verify(sessionRepository).save(session);
    }

    @Test
    void shouldSendReminderAndKeepPendingWhenUserStillNotFollowing() {
        FollowGateSession session = createSession(
                FollowGateStatus.PENDING_FOLLOW,
                "Here is your link: https://example.com",
                null
        );
        when(sessionRepository.findByGateToken(GATE_TOKEN)).thenReturn(Optional.of(session));
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(messagingClient.checkFollowerStatus(SENDER_ID, ACCESS_TOKEN))
                .thenReturn(FollowerCheckStatus.NOT_FOLLOWING);

        String outcome = service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID,
                SENDER_ID,
                IG_ACCOUNT_ID,
                "FOLLOW_GATE:" + GATE_TOKEN,
                "Done ✅",
                "mid.pb2",
                1796277600L
        ));

        assertEquals("STILL_NOT_FOLLOWING", outcome);
        assertEquals(FollowGateStatus.PENDING_FOLLOW, session.getStatus());
        assertEquals(1, session.getCheckAttempts());
        verify(messagingClient).sendDirectMessage(
                eq(IG_ACCOUNT_ID),
                eq(SENDER_ID),
                contains("Please follow @abhay first"),
                argThat(card -> card != null && card.buttons().size() == 2),
                eq(ACCESS_TOKEN)
        );
        verifyNoInteractions(statusService);
    }

    @Test
    void shouldBeIdempotentWhenAlreadyUnlocked() {
        FollowGateSession session = createSession(FollowGateStatus.UNLOCKED, "Secret link", null);
        when(sessionRepository.findByGateToken(GATE_TOKEN)).thenReturn(Optional.of(session));

        String outcome = service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID,
                SENDER_ID,
                IG_ACCOUNT_ID,
                "FOLLOW_GATE:" + GATE_TOKEN,
                "Done ✅",
                "mid.pb3",
                1796277600L
        ));

        assertEquals("ALREADY_UNLOCKED", outcome);
        verifyNoInteractions(messagingClient, accessTokenService, statusService);
    }

    @Test
    void shouldUnlockWhenUserRepliesInDmWithTextAfterFollowing() {
        FollowGateSession session = createSession(FollowGateStatus.PENDING_FOLLOW, "Unlocked message!", null);
        when(sessionRepository.findPendingSessionsForUser(
                IG_ACCOUNT_ID, IG_ACCOUNT_ID, SENDER_ID, FollowGateStatus.PENDING_FOLLOW))
                .thenReturn(List.of(session));
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(messagingClient.checkFollowerStatus(SENDER_ID, ACCESS_TOKEN))
                .thenReturn(FollowerCheckStatus.FOLLOWING);
        PrivateReplyResponse unlockResponse = new PrivateReplyResponse(SENDER_ID, "mid.msgunlock1");
        when(messagingClient.sendDirectMessage(
                IG_ACCOUNT_ID, SENDER_ID, "Unlocked message!", null, ACCESS_TOKEN))
                .thenReturn(unlockResponse);

        for (String text : List.of("done", "followed", "hi")) {
            session.setStatus(FollowGateStatus.PENDING_FOLLOW);
            String outcome = service.handleMessageEvent(new InstagramMessageEvent(
                    IG_ACCOUNT_ID,
                    SENDER_ID,
                    IG_ACCOUNT_ID,
                    text,
                    null,
                    "mid.in." + text,
                    1796277600L
            ));
            assertEquals("UNLOCKED", outcome);
        }

        verify(statusService, times(3)).markUnlockedSent(10L, unlockResponse);
    }

    @Test
    void rejectsWrongSenderAndPreviouslyClaimedEventsBeforeTokenAccess() {
        var session = createSession(FollowGateStatus.PENDING_FOLLOW, "Private", null);
        when(sessionRepository.findByGateToken(GATE_TOKEN)).thenReturn(Optional.of(session));
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(sessionRepository.claimEvent(IG_ACCOUNT_ID, "mid.used")).thenReturn(0);
        assertEquals("RECIPIENT_MISMATCH", service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID, "other", IG_ACCOUNT_ID, "FOLLOW_GATE:" + GATE_TOKEN, "", "mid.a", 1L)));
        assertEquals("DUPLICATE", service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID, SENDER_ID, IG_ACCOUNT_ID, "FOLLOW_GATE:" + GATE_TOKEN, "", "mid.used", 1L)));
        when(entitlements.hasFeature(1L, "follow_gate"))
                .thenReturn(EntitlementResult.unavailable(EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION));
        assertEquals("FEATURE_UNAVAILABLE", service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID, SENDER_ID, IG_ACCOUNT_ID, "FOLLOW_GATE:" + GATE_TOKEN, "", "mid.expired", 1L)));
        session.setCreatedAt(Instant.now().minusSeconds(60));
        assertEquals("STALE_EVENT", service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID, SENDER_ID, IG_ACCOUNT_ID, "FOLLOW_GATE:" + GATE_TOKEN, "", "mid.old", 1L)));
        verifyNoInteractions(accessTokenService, statusService);
    }

    private FollowGateSession createSession(FollowGateStatus status, String replyMessage, String dmCardJson) {
        User user = new User();
        user.setId(1L);

        InstagramAccount account = new InstagramAccount();
        account.setId(5L);
        account.setIgUserId(IG_ACCOUNT_ID);
        account.setUsername("abhay");

        AutomationRule rule = new AutomationRule();
        rule.setId(2L);
        rule.setFollowGateEnabled(true);

        MessageDelivery delivery = new MessageDelivery();
        delivery.setId(10L);

        return FollowGateSession.builder()
                .id(100L)
                .gateToken(GATE_TOKEN)
                .user(user)
                .instagramAccount(account)
                .automationRule(rule)
                .messageDelivery(delivery)
                .igAccountId(IG_ACCOUNT_ID)
                .igUsername("abhay")
                .commentId("17900000000000001")
                .commenterId(SENDER_ID)
                .recipientIgId(SENDER_ID)
                .targetReplyMessage(replyMessage)
                .targetDmCardPayload(dmCardJson)
                .status(status)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
    }

    @Test
    void preSendFailureAndExplicitThrottlingAllowRedeliveryButTimeoutKeepsUnlockClaim() {
        var session = createSession(FollowGateStatus.PENDING_FOLLOW, "Private", null);
        when(sessionRepository.findByGateToken(GATE_TOKEN)).thenReturn(Optional.of(session));
        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(accessTokenService.getAccessToken(1L, 5L, IG_ACCOUNT_ID)).thenReturn(ACCESS_TOKEN);
        when(messagingClient.checkFollowerStatus(SENDER_ID, ACCESS_TOKEN))
                .thenReturn(FollowerCheckStatus.UNKNOWN, FollowerCheckStatus.FOLLOWING);
        var event = new InstagramPostbackEvent(IG_ACCOUNT_ID, SENDER_ID, IG_ACCOUNT_ID,
                "FOLLOW_GATE:" + GATE_TOKEN, "", "mid.retry", 1L);
        assertThrows(IllegalStateException.class, () -> service.handlePostbackEvent(event));
        verify(sessionRepository).releaseEvent(IG_ACCOUNT_ID, "mid.retry");
        when(messagingClient.sendDirectMessage(IG_ACCOUNT_ID, SENDER_ID, "Private", null, ACCESS_TOKEN))
                .thenThrow(new IllegalStateException("META_HTTP_429"), new IllegalStateException("META_DELIVERY_UNKNOWN"));
        assertThrows(IllegalStateException.class, () -> service.handlePostbackEvent(event));
        assertThrows(IllegalStateException.class, () -> service.handlePostbackEvent(event));
        verify(sessionRepository, times(2)).releaseEvent(IG_ACCOUNT_ID, "mid.retry");
        verify(sessionRepository, times(1)).releaseEvent(IG_ACCOUNT_ID, "unlock:" + GATE_TOKEN);
        when(sessionRepository.claimEvent(IG_ACCOUNT_ID, "unlock:" + GATE_TOKEN)).thenReturn(0);
        assertEquals("UNLOCK_ALREADY_ATTEMPTED", service.handlePostbackEvent(new InstagramPostbackEvent(
                IG_ACCOUNT_ID, SENDER_ID, IG_ACCOUNT_ID, "FOLLOW_GATE:" + GATE_TOKEN, "", "mid.other", 2L)));
        verify(messagingClient, times(2)).sendDirectMessage(IG_ACCOUNT_ID, SENDER_ID, "Private", null, ACCESS_TOKEN);
        verifyNoInteractions(statusService);
    }
}
