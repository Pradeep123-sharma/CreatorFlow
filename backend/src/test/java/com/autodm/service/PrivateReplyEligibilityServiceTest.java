package com.autodm.service;

import com.autodm.entity.InstagramAccount;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.entity.User;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.MessageDeliveryRepository;
import com.autodm.repository.InstagramWebhookEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PrivateReplyEligibilityServiceTest {

    private MessageDeliveryRepository deliveryRepository;

    private InstagramWebhookEventRepository eventRepository;

    private PrivateReplyEligibilityService service;

    private InstagramWebhookEvent event;

    private InstagramAccount account;

    private User user;

    @BeforeEach
    void setUp() {

        deliveryRepository =
                mock(MessageDeliveryRepository.class);

        eventRepository =
                mock(InstagramWebhookEventRepository.class);

        service = new PrivateReplyEligibilityService(
                deliveryRepository,
                eventRepository
        );

        user = new User();
        user.setId(1L);

        account = new InstagramAccount();

        account.setId(5L);
        account.setUser(user);
        account.setIgUserId("17841400000000001");
        account.setEncryptedAccessToken("dummy-encrypted-token");

        account.setTokenExpiresAt(
                Instant.now().plus(Duration.ofDays(30))
        );

        event = new InstagramWebhookEvent();

        event.setId(1L);
        event.setUser(user);
        event.setInstagramAccount(account);
        event.setIgAccountId(account.getIgUserId());
        event.setCommentId("17900000000000001");
        event.setCommenterId("123456789");
        event.setCommentText("LINK");
        event.setMediaId("18000000000000001");
        event.setStatus(WebhookEventStatus.PENDING);

        event.setEventTimestamp(
                Instant.now()
                        .minusSeconds(60)
                        .getEpochSecond()
        );
    }


    @Test
    void shouldAllowValidEvent() {

        var result = service.evaluate(event);

        assertTrue(result.eligible());

        assertEquals("ELIGIBLE", result.reason());
    }


    @Test
    void shouldRejectNullEvent() {

        assertRejected(null, "EVENT_REQUIRED");
    }


    @Test
    void shouldRejectProcessedEvent() {

        event.setStatus(WebhookEventStatus.PROCESSED);

        assertRejected(event, "EVENT_NOT_PENDING");
    }


    @Test
    void shouldRejectProcessingEvent() {

        event.setStatus(WebhookEventStatus.PROCESSING);

        assertRejected(event, "EVENT_NOT_PENDING");
    }


    @Test
    void shouldRejectMissingCommentId() {

        event.setCommentId(null);

        assertRejected(event, "COMMENT_ID_REQUIRED");
    }


    @Test
    void shouldRejectBlankCommentId() {

        event.setCommentId(" ");

        assertRejected(event, "COMMENT_ID_REQUIRED");
    }


    @Test
    void shouldRejectMissingInstagramAccountId() {

        event.setIgAccountId(null);

        assertRejected(
                event,
                "INSTAGRAM_ACCOUNT_ID_REQUIRED"
        );
    }


    @Test
    void shouldRejectMissingCommenterId() {

        event.setCommenterId(null);

        assertRejected(event, "COMMENTER_ID_REQUIRED");
    }


    @Test
    void shouldRejectMissingInstagramAccount() {

        event.setInstagramAccount(null);

        assertRejected(event, "ACCOUNT_NOT_AVAILABLE");
    }


    @Test
    void shouldRejectMissingEventUser() {

        event.setUser(null);

        assertRejected(event, "ACCOUNT_NOT_AVAILABLE");
    }


    @Test
    void shouldRejectMissingAccountOwner() {

        account.setUser(null);

        assertRejected(event, "ACCOUNT_NOT_AVAILABLE");
    }


    @Test
    void shouldRejectAccountOwnershipMismatch() {

        User anotherUser = new User();

        anotherUser.setId(2L);

        event.setUser(anotherUser);

        assertRejected(
                event,
                "ACCOUNT_OWNERSHIP_MISMATCH"
        );
    }


    @Test
    void shouldRejectInstagramAccountMismatch() {

        event.setIgAccountId("999999999");

        assertRejected(
                event,
                "INSTAGRAM_ACCOUNT_MISMATCH"
        );
    }


    @Test
    void shouldRejectSelfComment() {

        event.setCommenterId(account.getIgUserId());

        assertRejected(event, "SELF_COMMENT");
    }


    @Test
    void shouldRejectExpiredAccessToken() {

        account.setTokenExpiresAt(
                Instant.now().minusSeconds(60)
        );

        assertRejected(event, "ACCESS_TOKEN_EXPIRED");
    }


    @Test
    void shouldAllowTokenWithoutExpiration() {

        account.setTokenExpiresAt(null);

        var result = service.evaluate(event);

        assertTrue(result.eligible());
    }


    @Test
    void shouldRejectMissingEncryptedToken() {

        account.setEncryptedAccessToken(null);

        assertRejected(
                event,
                "ACCESS_TOKEN_NOT_AVAILABLE"
        );
    }


    @Test
    void shouldRejectBlankEncryptedToken() {

        account.setEncryptedAccessToken(" ");

        assertRejected(
                event,
                "ACCESS_TOKEN_NOT_AVAILABLE"
        );
    }


    @Test
    void shouldRejectMissingTimestamp() {

        event.setEventTimestamp(null);

        assertRejected(
                event,
                "EVENT_TIMESTAMP_REQUIRED"
        );
    }


    @Test
    void shouldRejectNegativeTimestamp() {

        event.setEventTimestamp(-100L);

        assertRejected(
                event,
                "EVENT_TIMESTAMP_REQUIRED"
        );
    }


    @Test
    void shouldRejectInvalidTimestamp() {

        event.setEventTimestamp(Long.MAX_VALUE);

        assertRejected(
                event,
                "INVALID_EVENT_TIMESTAMP"
        );
    }


    @Test
    void shouldRejectFutureTimestamp() {

        event.setEventTimestamp(
                Instant.now()
                        .plusSeconds(3600)
                        .getEpochSecond()
        );

        assertRejected(
                event,
                "FUTURE_EVENT_TIMESTAMP"
        );
    }


    @Test
    void shouldRejectOldEvent() {

        event.setEventTimestamp(
                Instant.now()
                        .minus(Duration.ofDays(8))
                        .getEpochSecond()
        );

        assertRejected(
                event,
                "PRIVATE_REPLY_WINDOW_EXPIRED"
        );
    }


    @Test
    void shouldAllowEventWithinReplyWindow() {

        event.setEventTimestamp(
                Instant.now()
                        .minus(Duration.ofDays(6))
                        .getEpochSecond()
        );

        assertTrue(
                service.evaluate(event).eligible()
        );
    }


    @Test
    void shouldRejectExistingDelivery() {

        when(
                deliveryRepository
                        .existsByIgAccountIdAndCommentId(
                                event.getIgAccountId(),
                                event.getCommentId()
                        )
        ).thenReturn(true);

        assertRejected(
                event,
                "DELIVERY_ALREADY_EXISTS"
        );
    }


    @Test
    void shouldNotQueryRepositoryForInvalidEvent() {

        event.setCommentId(null);

        service.evaluate(event);

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldCheckDuplicateUsingPermanentAccountId() {

        service.evaluate(event);

        verify(deliveryRepository, times(1))
                .existsByIgAccountIdAndCommentId(
                        event.getIgAccountId(),
                        event.getCommentId()
                );
    }

    private void assertRejected(
            InstagramWebhookEvent event,
            String expectedReason
    ) {

        var result = service.evaluate(event);

        assertFalse(result.eligible());

        assertEquals(
                expectedReason,
                result.reason()
        );
    }


    @Test
    void shouldEvaluateExistingEventById() {

        when(eventRepository.findById(1L))
                .thenReturn(Optional.of(event));

        var result = service.evaluateById(1L);

        assertTrue(result.eligible());

        assertEquals("ELIGIBLE", result.reason());

        verify(eventRepository).findById(1L);
    }


    @Test
    void shouldRejectMissingEventById() {

        when(eventRepository.findById(1L))
                .thenReturn(Optional.empty());

        var result = service.evaluateById(1L);

        assertFalse(result.eligible());

        assertEquals(
                "EVENT_NOT_FOUND",
                result.reason()
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectInvalidEventId() {

        var result = service.evaluateById(0L);

        assertFalse(result.eligible());

        assertEquals(
                "INVALID_EVENT_ID",
                result.reason()
        );

        verifyNoInteractions(
                eventRepository,
                deliveryRepository
        );
    }


    @Test
    void shouldRejectNullEventId() {

        var result = service.evaluateById(null);

        assertFalse(result.eligible());

        assertEquals(
                "INVALID_EVENT_ID",
                result.reason()
        );

        verifyNoInteractions(
                eventRepository,
                deliveryRepository
        );
    }


    @Test
    void storyRepliesHaveAShorterMessagingWindow() {
        event.setEventTimestamp(Instant.now().minus(Duration.ofHours(25)).getEpochSecond());
        assertTrue(service.evaluate(event).eligible());
        event.setCommentId(StoryReply.key("mid.1"));
        assertFalse(service.evaluate(event).eligible());
        event.setEventTimestamp(Instant.now().minusSeconds(60).getEpochSecond());
        assertTrue(service.evaluate(event).eligible());
    }
}
