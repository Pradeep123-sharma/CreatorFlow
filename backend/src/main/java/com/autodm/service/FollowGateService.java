package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.InstagramMessageEvent;
import com.autodm.dto.InstagramPostbackEvent;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.dto.SelectedAutomationRule;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.FollowGateSession;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.entity.MessageDelivery;
import com.autodm.entity.User;
import com.autodm.enums.ActivityEventType;
import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
import com.autodm.enums.FollowGateStatus;
import com.autodm.enums.FollowerCheckStatus;
import com.autodm.repository.FollowGateSessionRepository;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class FollowGateService {

    public static final String POSTBACK_PREFIX = "FOLLOW_GATE:";
    private static final Duration SESSION_TTL = Duration.ofDays(7);
    private static final String FOLLOW_BUTTON_TITLE = "Follow";
    private static final String DONE_BUTTON_TITLE = "I Followed";

    private final FollowGateSessionRepository sessionRepository;
    private final InstagramMessagingClient messagingClient;
    private final InstagramAccessTokenService accessTokenService;
    private final MessageDeliveryStatusService statusService;
    private final EntityManager entityManager;
    private final ObjectMapper objectMapper;
    private final ActivityLogService activityLogService;

    @Autowired
    public FollowGateService(
            FollowGateSessionRepository sessionRepository,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            MessageDeliveryStatusService statusService,
            EntityManager entityManager,
            ObjectMapper objectMapper,
            ActivityLogService activityLogService
    ) {
        this.sessionRepository = sessionRepository;
        this.messagingClient = messagingClient;
        this.accessTokenService = accessTokenService;
        this.statusService = statusService;
        this.entityManager = entityManager;
        this.objectMapper = objectMapper;
        this.activityLogService = activityLogService;
    }

    public FollowGateService(
            FollowGateSessionRepository sessionRepository,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            MessageDeliveryStatusService statusService,
            EntityManager entityManager,
            ObjectMapper objectMapper
    ) {
        this(
                sessionRepository,
                messagingClient,
                accessTokenService,
                statusService,
                entityManager,
                objectMapper,
                null
        );
    }

    public FollowGateService(
            FollowGateSessionRepository sessionRepository,
            InstagramMessagingClient messagingClient,
            InstagramAccessTokenService accessTokenService,
            MessageDeliveryStatusService statusService,
            EntityManager entityManager
    ) {
        this(
                sessionRepository,
                messagingClient,
                accessTokenService,
                statusService,
                entityManager,
                JsonMapper.builder().build(),
                null
        );
    }

    public String generateGateToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public DmCardPayload buildFollowGateCard(
            String igUsername,
            String customMessage,
            String gateToken,
            boolean reminder
    ) {
        return buildFollowGateCard(igUsername, customMessage, null, null, gateToken, reminder);
    }

    public DmCardPayload buildFollowGateCard(
            String igUsername,
            String customMessage,
            String customFollowButtonTitle,
            String customDoneButtonTitle,
            String gateToken,
            boolean reminder
    ) {
        String cleanUsername = sanitizeUsername(igUsername);
        String resolvedFollowTitle = resolveButtonTitle(customFollowButtonTitle, FOLLOW_BUTTON_TITLE);
        String resolvedDoneTitle = resolveButtonTitle(customDoneButtonTitle, DONE_BUTTON_TITLE);
        String promptText = resolvePromptText(cleanUsername, customMessage, resolvedDoneTitle, reminder);

        List<DmCardPayload.Button> buttons = new ArrayList<>(2);
        if (cleanUsername != null) {
            buttons.add(new DmCardPayload.Button(
                    DmCardButtonType.WEB_URL,
                    resolvedFollowTitle,
                    "https://www.instagram.com/" + cleanUsername + "/",
                    null
            ));
        }

        buttons.add(new DmCardPayload.Button(
                DmCardButtonType.POSTBACK,
                resolvedDoneTitle,
                null,
                POSTBACK_PREFIX + gateToken
        ));

        return new DmCardPayload(
                DmCardTemplateType.BUTTON,
                promptText,
                null,
                null,
                null,
                buttons
        );
    }

    @Transactional
    public FollowGateSession createPendingSession(
            Long eventId,
            Long deliveryId,
            SelectedAutomationRule rule,
            String gateToken,
            String targetDmCardPayload,
            PrivateReplyResponse gateResponse
    ) {
        Instant now = Instant.now();
        String igUsername = sanitizeUsername(rule.instagramUsername());
        String recipientIgId = gateResponse != null && gateResponse.recipientId() != null
                ? gateResponse.recipientId()
                : rule.commenterId();

        FollowGateSession session = FollowGateSession.builder()
                .gateToken(gateToken)
                .user(entityManager.getReference(User.class, rule.userId()))
                .instagramAccount(entityManager.getReference(InstagramAccount.class, rule.instagramAccountId()))
                .automationRule(entityManager.getReference(AutomationRule.class, rule.ruleId()))
                .webhookEvent(eventId != null ? entityManager.getReference(InstagramWebhookEvent.class, eventId) : null)
                .messageDelivery(deliveryId != null ? entityManager.getReference(MessageDelivery.class, deliveryId) : null)
                .igAccountId(rule.igAccountId())
                .igUsername(igUsername != null ? igUsername : rule.igAccountId())
                .followButtonTitle(resolveOptionalButtonTitle(rule.followGateFollowButtonTitle()))
                .doneButtonTitle(resolveOptionalButtonTitle(rule.followGateDoneButtonTitle()))
                .commentId(rule.commentId())
                .commenterId(rule.commenterId())
                .recipientIgId(recipientIgId)
                .targetReplyMessage(rule.replyMessage())
                .targetDmCardPayload(targetDmCardPayload)
                .status(FollowGateStatus.PENDING_FOLLOW)
                .checkAttempts(0)
                .expiresAt(now.plus(SESSION_TTL))
                .build();

        return sessionRepository.save(session);
    }

    @Transactional
    public String handlePostbackEvent(InstagramPostbackEvent postbackEvent) {
        if (postbackEvent == null || postbackEvent.payload() == null) {
            return "IGNORED";
        }
        String payload = postbackEvent.payload().strip();
        if (!payload.startsWith(POSTBACK_PREFIX)) {
            return "IGNORED";
        }
        String gateToken = payload.substring(POSTBACK_PREFIX.length()).strip();
        if (gateToken.isBlank()) {
            return "INVALID_GATE_TOKEN";
        }

        Optional<FollowGateSession> found = sessionRepository.findByGateToken(gateToken);
        if (found.isEmpty()) {
            log.warn("Follow gate session not found for igAccountId={}", postbackEvent.igAccountId());
            return "SESSION_NOT_FOUND";
        }

        FollowGateSession session = found.get();
        boolean accountMatches = session.getIgAccountId().equals(postbackEvent.igAccountId())
                || (postbackEvent.recipientId() != null && session.getIgAccountId().equals(postbackEvent.recipientId()));
        if (!accountMatches) {
            log.warn("Follow gate account mismatch for sessionId={} expected={} actual={} recipient={}",
                    session.getId(), session.getIgAccountId(), postbackEvent.igAccountId(), postbackEvent.recipientId());
            return "ACCOUNT_MISMATCH";
        }

        return verifyFollowAndRespond(session, postbackEvent.senderId(), nowFallback());
    }

    @Transactional
    public String handleMessageEvent(InstagramMessageEvent messageEvent) {
        if (messageEvent == null || messageEvent.senderId() == null) {
            return "IGNORED";
        }

        if (messageEvent.quickReplyPayload() != null
                && messageEvent.quickReplyPayload().strip().startsWith(POSTBACK_PREFIX)) {
            return handlePostbackEvent(new InstagramPostbackEvent(
                    messageEvent.igAccountId(),
                    messageEvent.senderId(),
                    messageEvent.recipientId(),
                    messageEvent.quickReplyPayload(),
                    messageEvent.text(),
                    messageEvent.messageId(),
                    messageEvent.eventTimestamp()
            ));
        }

        Optional<FollowGateSession> pending = sessionRepository.findPendingSessionsForUser(
                messageEvent.igAccountId(),
                messageEvent.recipientId() != null ? messageEvent.recipientId() : messageEvent.igAccountId(),
                messageEvent.senderId(),
                FollowGateStatus.PENDING_FOLLOW
        ).stream().findFirst();
        if (pending.isEmpty()) {
            return "NO_PENDING_SESSION";
        }

        return verifyFollowAndRespond(pending.get(), messageEvent.senderId(), Instant.now());
    }

    private Instant nowFallback() {
        return Instant.now();
    }

    private String verifyFollowAndRespond(FollowGateSession session, String senderId, Instant now) {
        if (session.getStatus() == FollowGateStatus.UNLOCKED) {
            return "ALREADY_UNLOCKED";
        }

        if (session.getStatus() == FollowGateStatus.EXPIRED
                || (session.getExpiresAt() != null && session.getExpiresAt().isBefore(now))) {
            session.setStatus(FollowGateStatus.EXPIRED);
            sessionRepository.save(session);
            return "EXPIRED";
        }

        if (!messagingClient.isMessagingEnabled()) {
            return "MESSAGING_DISABLED";
        }

        String recipientId = senderId != null && !senderId.isBlank()
                ? senderId
                : session.getRecipientIgId();

        if (recipientId == null || recipientId.isBlank()) {
            return "RECIPIENT_MISSING";
        }

        String accessToken = accessTokenService.getAccessToken(
                session.getUser().getId(),
                session.getInstagramAccount().getId(),
                session.getIgAccountId()
        );

        FollowerCheckStatus followerStatus = messagingClient.checkFollowerStatus(recipientId, accessToken);
        log.info("Follow gate follower re-check sessionId={} recipientId={} followerStatus={}",
                session.getId(), recipientId, followerStatus);
        session.setCheckAttempts(session.getCheckAttempts() + 1);
        session.setLastCheckedAt(now);

        if (followerStatus == FollowerCheckStatus.FOLLOWING) {
            DmCardPayload targetCard = deserializeDmCard(session.getTargetDmCardPayload());
            PrivateReplyResponse unlockResponse = messagingClient.sendDirectMessage(
                    session.getIgAccountId(),
                    recipientId,
                    session.getTargetReplyMessage(),
                    targetCard,
                    accessToken
            );

            session.setStatus(FollowGateStatus.UNLOCKED);
            session.setUnlockedAt(now);
            session.setRecipientIgId(recipientId);
            sessionRepository.save(session);

            if (session.getMessageDelivery() != null) {
                statusService.markUnlockedSent(session.getMessageDelivery().getId(), unlockResponse);
            }

            recordSessionActivity(session, ActivityEventType.DM_SENT, "Follow gate unlocked — DM sent");

            log.info("Follow gate unlocked for sessionId={} igAccountId={} recipientId={}",
                    session.getId(), session.getIgAccountId(), recipientId);
            return "UNLOCKED";
        }

        sessionRepository.save(session);
        DmCardPayload reminderCard = buildFollowGateCard(
                session.getIgUsername(),
                null,
                session.getFollowButtonTitle(),
                session.getDoneButtonTitle(),
                session.getGateToken(),
                true
        );
        messagingClient.sendDirectMessage(
                session.getIgAccountId(),
                recipientId,
                reminderCard.title(),
                reminderCard,
                accessToken
        );

        recordSessionActivity(session, ActivityEventType.GATE_BLOCKED, "Follow gate re-check: user not following yet");

        log.info("Follow gate re-check still not following for sessionId={} status={}",
                session.getId(), followerStatus);
        return "STILL_NOT_FOLLOWING";
    }

    private void recordSessionActivity(
            FollowGateSession session,
            ActivityEventType eventType,
            String details
    ) {
        if (activityLogService == null || session == null || session.getUser() == null) {
            return;
        }
        try {
            InstagramWebhookEvent webhookEvent = session.getWebhookEvent();
            AutomationRule rule = session.getAutomationRule();
            Long accountId = session.getInstagramAccount() != null ? session.getInstagramAccount().getId() : null;
            activityLogService.record(
                    session.getUser().getId(),
                    accountId,
                    session.getIgAccountId(),
                    session.getIgUsername(),
                    rule != null ? rule.getId() : null,
                    rule != null ? rule.getName() : null,
                    webhookEvent != null ? webhookEvent.getId() : null,
                    session.getCommentId(),
                    webhookEvent != null ? webhookEvent.getCommenterUsername() : null,
                    webhookEvent != null ? webhookEvent.getCommentText() : null,
                    eventType,
                    details
            );
        } catch (RuntimeException ex) {
            log.debug("Failed to record follow gate activity for sessionId={}: {}",
                    session.getId(), ex.getMessage());
        }
    }

    private DmCardPayload deserializeDmCard(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, DmCardPayload.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("DM_CARD_DESERIALIZATION_FAILED", ex);
        }
    }

    private static String resolvePromptText(
            String cleanUsername,
            String customMessage,
            String doneButtonTitle,
            boolean reminder
    ) {
        if (reminder) {
            return cleanUsername != null
                    ? "Please follow @" + cleanUsername + " first, then tap " + doneButtonTitle + " 👇"
                    : "Please follow first, then tap " + doneButtonTitle + " 👇";
        }
        if (customMessage != null && !customMessage.isBlank()) {
            String trimmed = customMessage.strip();
            return trimmed.length() > DmCardPayload.MAX_BUTTON_TEXT_LENGTH
                    ? trimmed.substring(0, DmCardPayload.MAX_BUTTON_TEXT_LENGTH)
                    : trimmed;
        }
        return "Follow first to unlock 👇";
    }

    private static String resolveOptionalButtonTitle(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) {
            return null;
        }
        String trimmed = rawTitle.strip();
        return trimmed.length() > DmCardPayload.MAX_BUTTON_TITLE_LENGTH
                ? trimmed.substring(0, DmCardPayload.MAX_BUTTON_TITLE_LENGTH)
                : trimmed;
    }

    private static String resolveButtonTitle(String customTitle, String defaultTitle) {
        String optional = resolveOptionalButtonTitle(customTitle);
        return optional != null ? optional : defaultTitle;
    }

    private static String sanitizeUsername(String username) {
        if (username == null) {
            return null;
        }
        String trimmed = username.strip();
        if (trimmed.startsWith("@")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.matches("[A-Za-z0-9._]{1,30}")) {
            return trimmed;
        }
        return null;
    }
}
