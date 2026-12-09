package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.ResolvedCommentEvent;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.User;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.UserRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InstagramWebhookEventServiceTest {

    @Autowired
    private InstagramWebhookEventService eventService;

    @Autowired
    private InstagramWebhookEventRepository eventRepository;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InstagramAccountService accountService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EntityManager entityManager;

    private User user;
    private InstagramAccount account;

    @BeforeEach
    void setUp() throws SQLException {


        try (var connection = dataSource.getConnection()) {

            assertEquals(
                    "auto_dm_test",
                    connection.getCatalog(),
                    "Tests must run only on auto_dm_test"
            );
        }

        String uniqueId = UUID.randomUUID().toString();

        user = new User();

        user.setEmail(
                "webhook-" + uniqueId + "@example.com"
        );

        user.setPasswordHash("unused-test-password");

        user = userRepository.saveAndFlush(user);

        String igUserId = "ig-" + uniqueId;

        accountService.saveAccount(
                user.getEmail(),
                igUserId,
                "webhook_test_account",
                "dummy_test_access_token",
                null
        );

        accountRepository.flush();

        account = accountRepository
                .findByIgUserId(igUserId)
                .orElseThrow();
    }

    private InstagramCommentEvent createEvent(
            String commentId) {

        return new InstagramCommentEvent(
                account.getIgUserId(),
                commentId,
                "LINK",
                "commenter123",
                "test_commenter",
                "media123",
                1796277600L
        );
    }

    private ResolvedCommentEvent resolveEvent(
            String commentId) {

        return new ResolvedCommentEvent(
                account.getId(),
                user.getId(),
                createEvent(commentId)
        );
    }

    private long countAccountEvents() {

        return eventRepository.findAll()
                .stream()
                .filter(event ->
                        account.getId().equals(
                                event.getInstagramAccount().getId()
                        )
                )
                .count();
    }

    @Test
    void shouldStoreNewCommentEvent() {

        eventService.storeEvents(
                List.of(resolveEvent("comment1"))
        );

        entityManager.clear();

        var savedEvent = eventRepository.findAll()
                .stream()
                .filter(event ->
                        account.getId().equals(
                                event.getInstagramAccount().getId()
                        )
                )
                .findFirst()
                .orElseThrow();

        assertEquals(
                user.getId(),
                savedEvent.getUser().getId()
        );

        assertEquals(
                account.getId(),
                savedEvent.getInstagramAccount().getId()
        );

        assertEquals(
                account.getIgUserId(),
                savedEvent.getIgAccountId()
        );

        assertEquals("comment1", savedEvent.getCommentId());

        assertEquals("LINK", savedEvent.getCommentText());

        assertEquals("commenter123",
                savedEvent.getCommenterId());

        assertEquals("test_commenter",
                savedEvent.getCommenterUsername());

        assertEquals("media123", savedEvent.getMediaId());

        assertEquals(
                Long.valueOf(1796277600L),
                savedEvent.getEventTimestamp()
        );

        assertEquals(
                WebhookEventStatus.PENDING,
                savedEvent.getStatus()
        );

        assertEquals(0, savedEvent.getRetryCount());

        assertNotNull(savedEvent.getCreatedAt());

        assertNull(savedEvent.getProcessedAt());

        assertEquals(1L, countAccountEvents());
    }

    @Test
    void shouldPreventDuplicateCommentEvents() {

        var event = resolveEvent("duplicate-comment");

        eventService.storeEvents(List.of(event));

        eventService.storeEvents(List.of(event));

        entityManager.clear();

        assertEquals(1L, countAccountEvents());
    }

    @Test
    void shouldStoreDifferentCommentEvents() {

        eventService.storeEvents(
                List.of(
                        resolveEvent("comment1"),
                        resolveEvent("comment2")
                )
        );

        entityManager.clear();

        assertEquals(2L, countAccountEvents());
    }

    @Test
    void shouldRejectIncorrectCustomerOwnership() {

        User anotherUser = new User();

        anotherUser.setEmail(
                "another-" + UUID.randomUUID()
                        + "@example.com"
        );

        anotherUser.setPasswordHash("unused-password");

        anotherUser =
                userRepository.saveAndFlush(anotherUser);

        var invalidEvent = new ResolvedCommentEvent(
                account.getId(),
                anotherUser.getId(),
                createEvent("invalid-owner-comment")
        );

        eventService.storeEvents(
                List.of(invalidEvent)
        );

        assertEquals(0L, countAccountEvents());
    }

    @Test
    void shouldIgnoreUnknownAccount() {

        var invalidEvent = new ResolvedCommentEvent(
                Long.MAX_VALUE,
                user.getId(),
                createEvent("unknown-account-comment")
        );

        long before = eventRepository.count();

        eventService.storeEvents(
                List.of(invalidEvent)
        );

        assertEquals(
                before,
                eventRepository.count()
        );
    }

    @Test
    void shouldIgnoreMismatchedInstagramId() {

        var invalidComment = new InstagramCommentEvent(
                "incorrect-instagram-id",
                "invalid-ig-comment",
                "LINK",
                "commenter123",
                "test_commenter",
                "media123",
                1796277600L
        );

        var invalidEvent = new ResolvedCommentEvent(
                account.getId(),
                user.getId(),
                invalidComment
        );

        eventService.storeEvents(
                List.of(invalidEvent)
        );

        assertEquals(0L, countAccountEvents());
    }

    @Test
    void shouldIgnoreDisconnectedAccount() {

        var event = resolveEvent(
                "disconnected-account-comment"
        );

        accountService.disconnect(user.getEmail());

        accountRepository.flush();

        entityManager.clear();

        long before = eventRepository.count();

        eventService.storeEvents(List.of(event));

        assertEquals(
                before,
                eventRepository.count()
        );
    }

    @Test
    void shouldNotResetProcessedEventOnDuplicate() {

        var event = resolveEvent("processed-comment");

        eventService.storeEvents(List.of(event));

        var savedEvent = eventRepository.findAll()
                .stream()
                .filter(item ->
                        account.getId().equals(
                                item.getInstagramAccount().getId()
                        )
                )
                .findFirst()
                .orElseThrow();

        savedEvent.setStatus(
                WebhookEventStatus.PROCESSED
        );

        savedEvent.setRetryCount(2);

        eventRepository.saveAndFlush(savedEvent);

        Long savedEventId = savedEvent.getId();

        entityManager.clear();


        eventService.storeEvents(List.of(event));

        entityManager.clear();

        var existingEvent = eventRepository
                .findById(savedEventId)
                .orElseThrow();

        assertEquals(
                WebhookEventStatus.PROCESSED,
                existingEvent.getStatus()
        );

        assertEquals(
                2,
                existingEvent.getRetryCount()
        );

        assertEquals(1L, countAccountEvents());
    }

    @Test
    void shouldHandleEmptyEventList() {

        long before = eventRepository.count();

        eventService.storeEvents(List.of());

        assertEquals(
                before,
                eventRepository.count()
        );
    }

    @Test
    void shouldRejectNullEventList() {

        assertThrows(
                IllegalArgumentException.class,
                () -> eventService.storeEvents(null)
        );
    }
}
