package com.autodm.service;

import com.autodm.entity.MessageDelivery;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.repository.MessageDeliveryRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.autodm.dto.PrivateReplyResponse;

import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class MessageDeliveryReservationServiceTest {

    @Autowired
    private MessageDeliveryReservationService service;

    @Autowired
    private MessageDeliveryRepository deliveryRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MessageDeliveryStatusService statusService;

    private Long userId;
    private Long accountId;
    private Long eventId;
    private Long ruleId;
    private Long replyVariantId;

    private String igAccountId;
    private String commentId;

    private boolean safeDatabase;

    @BeforeEach
    void setUp() throws Exception {

        try (var connection = dataSource.getConnection()) {

            assertEquals(
                    "auto_dm_test",
                    connection.getCatalog(),
                    "Tests must run only on auto_dm_test"
            );

            safeDatabase = true;
        }

        String suffix = UUID.randomUUID()
                .toString()
                .replaceAll("[^0-9]", "");

        igAccountId = "178414" + suffix;
        commentId = "179" + suffix;

        String email =
                UUID.randomUUID() + "@example.com";

        jdbcTemplate.update("""
                INSERT INTO users (
                    email,
                    password_hash
                )
                VALUES (?, ?)
                """,
                email,
                "dummy-password-hash"
        );

        userId = jdbcTemplate.queryForObject("""
                SELECT id FROM users
                WHERE email = ?
                """,
                Long.class,
                email
        );

        jdbcTemplate.update("""
                INSERT INTO instagram_accounts (
                    user_id,
                    ig_user_id,
                    username,
                    encrypted_access_token
                )
                VALUES (?, ?, ?, ?)
                """,
                userId,
                igAccountId,
                "test_account",
                "dummy-encrypted-token"
        );

        accountId = jdbcTemplate.queryForObject("""
                SELECT id FROM instagram_accounts
                WHERE ig_user_id = ?
                """,
                Long.class,
                igAccountId
        );

        jdbcTemplate.update("""
                INSERT INTO automation_rules (
                    instagram_account_id,
                    name,
                    active,
                    priority,
                    created_at
                )
                VALUES (
                    ?, ?, TRUE, 10,
                    CURRENT_TIMESTAMP - INTERVAL 1 HOUR
                )
                """,
                accountId,
                "Test automation"
        );

        ruleId = jdbcTemplate.queryForObject("""
                SELECT id FROM automation_rules
                WHERE instagram_account_id = ?
                """,
                Long.class,
                accountId
        );

        jdbcTemplate.update("""
                INSERT INTO automation_keywords (
                    automation_rule_id,
                    keyword,
                    match_type
                )
                VALUES (?, ?, ?)
                """,
                ruleId,
                "LINK",
                "EXACT"
        );

        jdbcTemplate.update("""
                INSERT INTO automation_reply_variants (
                    automation_rule_id,
                    reply_message,
                    weight,
                    position,
                    active
                )
                VALUES (?, ?, 1, 0, TRUE)
                """,
                ruleId,
                "Thanks for your interest!"
        );

        replyVariantId = jdbcTemplate.queryForObject("""
                SELECT id FROM automation_reply_variants
                WHERE automation_rule_id = ?
                """,
                Long.class,
                ruleId
        );

        jdbcTemplate.update("""
                INSERT INTO instagram_webhook_events (
                    user_id,
                    instagram_account_id,
                    ig_account_id,
                    comment_id,
                    comment_text,
                    commenter_id,
                    media_id,
                    event_timestamp,
                    status,
                    retry_count
                )
                VALUES (
                    ?, ?, ?, ?, ?, ?, ?,
                    UNIX_TIMESTAMP(), 'PENDING', 0
                )
                """,
                userId,
                accountId,
                igAccountId,
                commentId,
                "LINK",
                "123456789",
                "18000000000000001"
        );

        eventId = jdbcTemplate.queryForObject("""
                SELECT id
                FROM instagram_webhook_events
                WHERE instagram_account_id = ?
                    AND comment_id = ?
                """,
                Long.class,
                accountId,
                commentId
        );
    }

    @AfterEach
    void cleanUp() {

        if (!safeDatabase || userId == null) {
            return;
        }

        jdbcTemplate.update("""
                DELETE FROM message_deliveries
                WHERE user_id = ?
                    OR ig_account_id = ?
                """,
                userId,
                igAccountId
        );

        jdbcTemplate.update("""
                DELETE FROM users
                WHERE id = ?
                """,
                userId
        );
    }


    @Test
    void shouldReserveDeliverySuccessfully() {

        Long deliveryId = reserve().orElseThrow();

        MessageDelivery delivery =
                deliveryRepository.findById(deliveryId)
                        .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.PENDING,
                delivery.getStatus()
        );

        assertEquals(0, delivery.getAttemptCount());

        assertEquals(
                igAccountId,
                delivery.getIgAccountId()
        );

        assertEquals(
                commentId,
                delivery.getCommentId()
        );

        assertEquals(
                "Thanks for your interest!",
                delivery.getReplyMessage()
        );
    }


    @Test
    void shouldRejectDuplicateReservation() {

        assertTrue(reserve().isPresent());

        assertTrue(reserve().isEmpty());

        assertEquals(1L, countDeliveries());
    }


    @Test
    void shouldClaimPendingDelivery() {

        Long deliveryId = reserve().orElseThrow();

        assertTrue(
                service.claimDelivery(deliveryId)
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.PROCESSING,
                delivery.getStatus()
        );

        assertEquals(1, delivery.getAttemptCount());
    }


    @Test
    void shouldRejectSecondClaim() {

        Long deliveryId = reserve().orElseThrow();

        assertTrue(
                service.claimDelivery(deliveryId)
        );

        assertFalse(
                service.claimDelivery(deliveryId)
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(1, delivery.getAttemptCount());
    }


    @Test
    void shouldRejectMissingEvent() {

        var result = service.reserveDelivery(
                Long.MAX_VALUE,
                ruleId,
                replyVariantId,
                igAccountId,
                commentId,
                "Thanks for your interest!"
        );

        assertTrue(result.isEmpty());

        assertEquals(0L, countDeliveries());
    }


    @Test
    void shouldRejectMissingRule() {

        var result = service.reserveDelivery(
                eventId,
                Long.MAX_VALUE,
                replyVariantId,
                igAccountId,
                commentId,
                "Thanks for your interest!"
        );

        assertTrue(result.isEmpty());
    }


    @Test
    void shouldRejectInactiveRule() {

        jdbcTemplate.update("""
                UPDATE automation_rules
                SET active = FALSE
                WHERE id = ?
                """,
                ruleId
        );

        assertTrue(reserve().isEmpty());

        assertEquals(0L, countDeliveries());
    }


    @Test
    void shouldRejectProcessedEvent() {

        jdbcTemplate.update("""
                UPDATE instagram_webhook_events
                SET status = 'PROCESSED'
                WHERE id = ?
                """,
                eventId
        );

        assertTrue(reserve().isEmpty());
    }


    @Test
    void shouldRejectMediaMismatch() {

        jdbcTemplate.update("""
                UPDATE automation_rules
                SET media_id = ?
                WHERE id = ?
                """,
                "999999999",
                ruleId
        );

        assertTrue(reserve().isEmpty());
    }


    @Test
    void shouldRejectNewerRule() {

        jdbcTemplate.update("""
                UPDATE automation_rules
                SET created_at =
                    CURRENT_TIMESTAMP + INTERVAL 1 HOUR
                WHERE id = ?
                """,
                ruleId
        );

        assertTrue(reserve().isEmpty());
    }


    @Test
    void shouldRejectInvalidEventId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.reserveDelivery(
                        null,
                        ruleId,
                        replyVariantId,
                        igAccountId,
                        commentId,
                        "Thanks for your interest!"
                )
        );
    }


    @Test
    void shouldRejectInvalidDeliveryId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.claimDelivery(0L)
        );
    }


    @Test
    void shouldRejectMissingDelivery() {

        assertFalse(
                service.claimDelivery(Long.MAX_VALUE)
        );
    }


    @Test
    void shouldAllowOnlyOneConcurrentReservation()
            throws Exception {

        List<Optional<Long>> results =
                runConcurrently(10, this::reserve);

        long successfulReservations = results.stream()
                .filter(Optional::isPresent)
                .count();

        assertEquals(1L, successfulReservations);

        assertEquals(1L, countDeliveries());
    }


    @Test
    void shouldAllowOnlyOneConcurrentClaim()
            throws Exception {

        Long deliveryId = reserve().orElseThrow();

        List<Boolean> results = runConcurrently(
                10,
                () -> service.claimDelivery(deliveryId)
        );

        long successfulClaims = results.stream()
                .filter(Boolean.TRUE::equals)
                .count();

        assertEquals(1L, successfulClaims);

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.PROCESSING,
                delivery.getStatus()
        );

        assertEquals(1, delivery.getAttemptCount());
    }

    private Optional<Long> reserve() {

        return service.reserveDelivery(
                eventId,
                ruleId,
                replyVariantId,
                igAccountId,
                commentId,
                "Thanks for your interest!"
        );
    }

    private long countDeliveries() {

        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM message_deliveries
                WHERE ig_account_id = ?
                    AND comment_id = ?
                """,
                Long.class,
                igAccountId,
                commentId
        );

        return count == null ? 0 : count;
    }

    private <T> List<T> runConcurrently(
            int workers,
            Callable<T> task
    ) throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(workers);

        CountDownLatch ready =
                new CountDownLatch(workers);

        CountDownLatch start =
                new CountDownLatch(1);

        List<Future<T>> futures =
                new ArrayList<>();

        try {

            for (int i = 0; i < workers; i++) {

                futures.add(executor.submit(() -> {

                    ready.countDown();

                    if (!start.await(
                            15,
                            TimeUnit.SECONDS
                    )) {

                        throw new IllegalStateException(
                                "Worker start timeout"
                        );
                    }

                    return task.call();
                }));
            }

            assertTrue(
                    ready.await(15, TimeUnit.SECONDS)
            );

            start.countDown();

            List<T> results = new ArrayList<>();

            for (Future<T> future : futures) {

                results.add(
                        future.get(
                                30,
                                TimeUnit.SECONDS
                        )
                );
            }

            return results;

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30,
                            TimeUnit.SECONDS
                    )
            );
        }
    }


    @Test
    void shouldPersistSentDelivery() {

        Long deliveryId = reserveAndClaim();

        statusService.markSent(
                deliveryId,
                new PrivateReplyResponse(
                        "123456789",
                        "mid.test123"
                )
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.SENT,
                delivery.getStatus()
        );

        assertEquals(
                "mid.test123",
                delivery.getMetaMessageId()
        );

        assertEquals(
                "123456789",
                delivery.getMetaRecipientId()
        );

        assertNotNull(delivery.getSentAt());

        assertNull(delivery.getErrorCode());

        assertEquals(1, delivery.getAttemptCount());
    }


    @Test
    void shouldPersistFailedDelivery() {

        Long deliveryId = reserveAndClaim();

        statusService.markFailed(
                deliveryId,
                "META_HTTP_400"
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.FAILED,
                delivery.getStatus()
        );

        assertEquals(
                "META_HTTP_400",
                delivery.getErrorCode()
        );

        assertNull(delivery.getSentAt());

        assertEquals(1, delivery.getAttemptCount());
    }


    @Test
    void shouldPersistUnknownDelivery() {

        Long deliveryId = reserveAndClaim();

        statusService.markUnknown(
                deliveryId,
                "META_DELIVERY_UNKNOWN"
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.UNKNOWN,
                delivery.getStatus()
        );

        assertEquals(
                "META_DELIVERY_UNKNOWN",
                delivery.getErrorCode()
        );

        assertNull(delivery.getSentAt());
    }


    @Test
    void shouldPersistSkippedDelivery() {

        Long deliveryId = reserveAndClaim();

        statusService.markSkipped(
                deliveryId,
                "ACCESS_TOKEN_EXPIRED"
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.SKIPPED,
                delivery.getStatus()
        );

        assertEquals(
                "ACCESS_TOKEN_EXPIRED",
                delivery.getErrorCode()
        );

        assertEquals(1, delivery.getAttemptCount());

        assertNull(delivery.getSentAt());
    }


    @Test
    void shouldSkipDeliveryBeforeClaim() {

        Long deliveryId = reserve().orElseThrow();

        statusService.skipPending(
                deliveryId,
                "EVENT_NOT_ELIGIBLE"
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.SKIPPED,
                delivery.getStatus()
        );

        assertEquals(0, delivery.getAttemptCount());

        assertEquals(
                "EVENT_NOT_ELIGIBLE",
                delivery.getErrorCode()
        );

        assertFalse(service.claimDelivery(deliveryId));
    }


    @Test
    void shouldNotOverwriteSentDelivery() {

        Long deliveryId = reserveAndClaim();

        statusService.markSent(
                deliveryId,
                new PrivateReplyResponse(
                        "123456789",
                        "mid.test123"
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> statusService.markFailed(
                        deliveryId,
                        "META_HTTP_400"
                )
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.SENT,
                delivery.getStatus()
        );

        assertEquals(
                "mid.test123",
                delivery.getMetaMessageId()
        );

        assertNull(delivery.getErrorCode());
    }


    @Test
    void shouldNotReclaimUnknownDelivery() {

        Long deliveryId = reserveAndClaim();

        statusService.markUnknown(
                deliveryId,
                "META_DELIVERY_UNKNOWN"
        );

        assertFalse(service.claimDelivery(deliveryId));

        assertTrue(reserve().isEmpty());

        assertEquals(1L, countDeliveries());
    }


    @Test
    void shouldNotReclaimFailedDelivery() {

        Long deliveryId = reserveAndClaim();

        statusService.markFailed(
                deliveryId,
                "META_HTTP_400"
        );

        assertFalse(service.claimDelivery(deliveryId));

        assertTrue(reserve().isEmpty());
    }


    @Test
    void shouldNotMarkPendingDeliverySent() {

        Long deliveryId = reserve().orElseThrow();

        assertThrows(
                IllegalStateException.class,
                () -> statusService.markSent(
                        deliveryId,
                        new PrivateReplyResponse(
                                "123456789",
                                "mid.test123"
                        )
                )
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.PENDING,
                delivery.getStatus()
        );

        assertEquals(0, delivery.getAttemptCount());

        assertNull(delivery.getSentAt());
    }


    @Test
    void shouldRejectMissingDeliveryStatusUpdate() {

        assertThrows(
                IllegalStateException.class,
                () -> statusService.markUnknown(
                        Long.MAX_VALUE,
                        "META_DELIVERY_UNKNOWN"
                )
        );
    }


    @Test
    void shouldRejectPendingSkipAfterClaim() {

        Long deliveryId = reserveAndClaim();

        assertThrows(
                IllegalStateException.class,
                () -> statusService.skipPending(
                        deliveryId,
                        "EVENT_NOT_ELIGIBLE"
                )
        );

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.PROCESSING,
                delivery.getStatus()
        );
    }


    @Test
    void shouldAllowOnlyOneTerminalStatusUpdate()
            throws Exception {

        Long deliveryId = reserveAndClaim();

        List<Boolean> results = runConcurrently(
                10,
                () -> {

                    try {

                        statusService.markUnknown(
                                deliveryId,
                                "META_DELIVERY_UNKNOWN"
                        );

                        return true;

                    } catch (IllegalStateException exception) {

                        if ("DELIVERY_STATUS_TRANSITION_REJECTED"
                                .equals(exception.getMessage())) {

                            return false;
                        }

                        throw exception;
                    }
                }
        );

        long successfulUpdates = results.stream()
                .filter(Boolean.TRUE::equals)
                .count();

        assertEquals(1L, successfulUpdates);

        var delivery = deliveryRepository
                .findById(deliveryId)
                .orElseThrow();

        assertEquals(
                MessageDeliveryStatus.UNKNOWN,
                delivery.getStatus()
        );

        assertEquals(1, delivery.getAttemptCount());
    }

    private Long reserveAndClaim() {

        Long deliveryId = reserve().orElseThrow();

        assertTrue(service.claimDelivery(deliveryId));

        return deliveryId;
    }


    @Test
    void shouldRejectChangedReplyMessage() {
        jdbcTemplate.update(
                "UPDATE automation_reply_variants SET reply_message = ? WHERE id = ?",
                "Updated reply", replyVariantId);
        assertTrue(reserve().isEmpty());
        assertEquals(0L, countDeliveries());
    }

    @Test
    void shouldRejectCaseOnlyReplyMessageChange() {
        jdbcTemplate.update(
                "UPDATE automation_reply_variants SET reply_message = ? WHERE id = ?",
                "thanks for your interest!", replyVariantId);
        assertTrue(reserve().isEmpty());
        assertEquals(0L, countDeliveries());
    }

    @Test
    void shouldRejectInactiveVariantAndMissingVariant() {
        jdbcTemplate.update(
                "UPDATE automation_reply_variants SET active = FALSE WHERE id = ?",
                replyVariantId);
        assertTrue(reserve().isEmpty());
        assertTrue(service.reserveDelivery(
                eventId, ruleId, Long.MAX_VALUE, igAccountId, commentId, "Thanks for your interest!"
        ).isEmpty());
        assertEquals(0L, countDeliveries());
    }

    @Test
    void shouldSnapshotChosenReplyVariantIdAndMessage() {
        jdbcTemplate.update("""
                INSERT INTO automation_reply_variants (
                    automation_rule_id, reply_message, weight, position, active
                ) VALUES (?, ?, 2, 1, TRUE)
                """, ruleId, "Second variant reply!");
        Long secondVariantId = jdbcTemplate.queryForObject("""
                SELECT id FROM automation_reply_variants
                WHERE automation_rule_id = ? AND reply_message = ?
                """, Long.class, ruleId, "Second variant reply!");

        Long deliveryId = service.reserveDelivery(
                eventId, ruleId, secondVariantId, igAccountId, commentId, "Second variant reply!"
        ).orElseThrow();

        Long storedVariantId = jdbcTemplate.queryForObject(
                "SELECT reply_variant_id FROM message_deliveries WHERE id = ?",
                Long.class, deliveryId
        );
        String storedReplyMessage = jdbcTemplate.queryForObject(
                "SELECT reply_message FROM message_deliveries WHERE id = ?",
                String.class, deliveryId
        );

        assertEquals(secondVariantId, storedVariantId);
        assertEquals("Second variant reply!", storedReplyMessage);
    }

    @Test
    void shouldReserveDmCardDeliveryAndSnapshotPayload() {
        jdbcTemplate.update("""
                INSERT INTO automation_dm_cards (
                    automation_rule_id, template_type, title, subtitle, image_url, default_action_url, active
                ) VALUES (?, 'GENERIC', ?, ?, ?, ?, TRUE)
                """, ruleId, "Creator Guide", "Free PDF", "https://cdn.example.com/guide.png", "https://example.com/guide");

        Long dmCardId = jdbcTemplate.queryForObject(
                "SELECT id FROM automation_dm_cards WHERE automation_rule_id = ?",
                Long.class, ruleId
        );
        String cardJson = "{\"templateType\":\"GENERIC\",\"title\":\"Creator Guide\"}";

        Long deliveryId = service.reserveDelivery(
                eventId, ruleId, null, dmCardId, igAccountId, commentId, "Creator Guide", cardJson
        ).orElseThrow();

        Long storedCardId = jdbcTemplate.queryForObject(
                "SELECT dm_card_id FROM message_deliveries WHERE id = ?",
                Long.class, deliveryId
        );
        String storedCardPayload = jdbcTemplate.queryForObject(
                "SELECT dm_card_payload FROM message_deliveries WHERE id = ?",
                String.class, deliveryId
        );

        assertEquals(dmCardId, storedCardId);
        assertEquals(cardJson, storedCardPayload);
    }

    @Test
    void shouldRejectInactiveOrModifiedDmCard() {
        jdbcTemplate.update("""
                INSERT INTO automation_dm_cards (
                    automation_rule_id, template_type, title, active
                ) VALUES (?, 'GENERIC', ?, FALSE)
                """, ruleId, "Creator Guide");

        Long dmCardId = jdbcTemplate.queryForObject(
                "SELECT id FROM automation_dm_cards WHERE automation_rule_id = ?",
                Long.class, ruleId
        );
        String cardJson = "{\"templateType\":\"GENERIC\",\"title\":\"Creator Guide\"}";

        assertTrue(service.reserveDelivery(
                eventId, ruleId, null, dmCardId, igAccountId, commentId, "Creator Guide", cardJson
        ).isEmpty());

        jdbcTemplate.update("UPDATE automation_dm_cards SET active = TRUE WHERE id = ?", dmCardId);

        assertTrue(service.reserveDelivery(
                eventId, ruleId, null, dmCardId, igAccountId, commentId, "Different Title", cardJson
        ).isEmpty());
        assertEquals(0L, countDeliveries());
    }

    @Test
    void shouldRejectNullCommentTextWhenReservingInvalidTarget() {
        var missingTargetEx = assertThrows(IllegalArgumentException.class,
                () -> service.reserveDelivery(
                        eventId, ruleId, null, null, igAccountId, commentId, "Thanks", null));
        assertEquals("DELIVERY_TARGET_REQUIRED", missingTargetEx.getMessage());

        var ambiguousEx = assertThrows(IllegalArgumentException.class,
                () -> service.reserveDelivery(
                        eventId, ruleId, replyVariantId, 99L, igAccountId, commentId, "Thanks", "{}"));
        assertEquals("AMBIGUOUS_DELIVERY_TARGET", ambiguousEx.getMessage());

        var missingPayloadEx = assertThrows(IllegalArgumentException.class,
                () -> service.reserveDelivery(
                        eventId, ruleId, null, 99L, igAccountId, commentId, "Thanks", "  "));
        assertEquals("INVALID_DM_CARD_PAYLOAD", missingPayloadEx.getMessage());
    }

    @Test
    void shouldRejectBlankExpectedReplyMessage() {
        var exception = assertThrows(IllegalArgumentException.class,
                () -> service.reserveDelivery(
                        eventId, ruleId, replyVariantId, igAccountId, commentId, "   "));
        assertEquals("INVALID_REPLY_MESSAGE", exception.getMessage());
        assertEquals(0L, countDeliveries());
    }

    @Test
    void shouldRejectNullExpectedReplyMessage() {
        var exception = assertThrows(IllegalArgumentException.class,
                () -> service.reserveDelivery(
                        eventId, ruleId, replyVariantId, igAccountId, commentId, null));
        assertEquals("INVALID_REPLY_MESSAGE", exception.getMessage());
        assertEquals(0L, countDeliveries());
    }

    @Test
    void shouldRejectInvalidReplyVariantId() {
        var exception = assertThrows(IllegalArgumentException.class,
                () -> service.reserveDelivery(
                        eventId, ruleId, null, igAccountId, commentId, "Thanks for your interest!"));
        assertEquals("INVALID_REPLY_VARIANT_ID", exception.getMessage());
        assertEquals(0L, countDeliveries());
    }

}
