
package com.autodm.repository;

import com.autodm.entity.MessageDelivery;
import com.autodm.enums.MessageDeliveryStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface MessageDeliveryRepository
        extends JpaRepository<MessageDelivery, Long> {

    boolean existsByIgAccountIdAndCommentId(
            String igAccountId,
            String commentId
    );

    Optional<MessageDelivery> findByIgAccountIdAndCommentId(
            String igAccountId,
            String commentId
    );

    Optional<MessageDelivery> findByIdAndUser_Id(
            Long id,
            Long userId
    );

    long countByUser_IdAndStatus(
            Long userId,
            MessageDeliveryStatus status
    );

    @Query("""
            SELECT d.status AS status, COUNT(d) AS total
            FROM MessageDelivery d
            WHERE d.user.id = :userId
            GROUP BY d.status
            """)
    List<StatusCountProjection> countGroupedByStatusForUser(
            @Param("userId") Long userId
    );

    @Query("""
            SELECT d.status AS status, COUNT(d) AS total
            FROM MessageDelivery d
            GROUP BY d.status
            """)
    List<StatusCountProjection> countGroupedByStatus();

    @EntityGraph(attributePaths = {"user", "instagramAccount", "automationRule", "webhookEvent"})
    @Query("""
            SELECT d
            FROM MessageDelivery d
            LEFT JOIN d.instagramAccount acc
            LEFT JOIN d.user u
            WHERE (:status IS NULL OR d.status = :status)
              AND (
                    :search IS NULL
                    OR d.commentId LIKE CONCAT(:search, '%')
                    OR LOWER(d.replyMessage) LIKE LOWER(CONCAT('%', :search, '%'))
                    OR d.errorCode LIKE CONCAT(UPPER(:search), '%')
                    OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))
                    OR LOWER(acc.username) LIKE LOWER(CONCAT('%', :search, '%'))
                  )
            ORDER BY d.createdAt DESC, d.id DESC
            """)
    Page<MessageDelivery> findAdminDeliveries(
            @Param("status") MessageDeliveryStatus status,
            @Param("search") String search,
            Pageable pageable
    );

    interface StatusCountProjection {
        MessageDeliveryStatus getStatus();
        long getTotal();
    }

    @EntityGraph(attributePaths = {"instagramAccount", "automationRule", "replyVariant", "webhookEvent"})
    @Query("""
            SELECT d
            FROM MessageDelivery d
            LEFT JOIN d.instagramAccount acc
            WHERE d.user.id = :userId
              AND (:status IS NULL OR d.status = :status)
              AND (:accountId IS NULL OR acc.id = :accountId)
              AND (
                    :search IS NULL
                    OR d.commentId LIKE CONCAT(:search, '%')
                    OR LOWER(d.replyMessage) LIKE LOWER(CONCAT('%', :search, '%'))
                    OR d.errorCode LIKE CONCAT(UPPER(:search), '%')
                  )
            ORDER BY d.createdAt DESC, d.id DESC
            """)
    Page<MessageDelivery> findHistoryForUser(
            @Param("userId") Long userId,
            @Param("status") MessageDeliveryStatus status,
            @Param("accountId") Long accountId,
            @Param("search") String search,
            Pageable pageable
    );

    @Modifying
    @Query(value = """
            INSERT INTO message_deliveries (
                webhook_event_id,
                user_id,
                instagram_account_id,
                automation_rule_id,
                reply_variant_id,
                dm_card_id,
                ig_account_id,
                comment_id,
                reply_message,
                dm_card_payload,
                status,
                attempt_count
            )
            SELECT
                e.id,
                e.user_id,
                a.id,
                r.id,
                :replyVariantId,
                :dmCardId,
                a.ig_user_id,
                e.comment_id,
                :replyMessage,
                :dmCardPayload,
                'PENDING',
                0
            FROM instagram_webhook_events e
            JOIN instagram_accounts a
                ON a.id = e.instagram_account_id
            JOIN automation_rules r
                ON r.instagram_account_id = a.id
            WHERE e.id = :eventId
                AND r.id = :ruleId
                AND e.user_id = a.user_id
                AND e.ig_account_id = a.ig_user_id
                AND e.status = 'PENDING'
                AND r.active = TRUE
                AND r.created_at < e.created_at
                AND (
                    (r.media_id IS NULL AND NOT EXISTS (
                        SELECT 1
                        FROM automation_rule_media m0
                        WHERE m0.automation_rule_id = r.id
                    ))
                    OR r.media_id = e.media_id
                    OR EXISTS (
                        SELECT 1
                        FROM automation_rule_media m
                        WHERE m.automation_rule_id = r.id
                          AND m.media_id = e.media_id
                    )
                )
                AND (
                    (:replyVariantId IS NOT NULL
                        AND :dmCardId IS NULL
                        AND :dmCardPayload IS NULL
                        AND EXISTS (
                            SELECT 1
                            FROM automation_reply_variants v
                            WHERE v.id = :replyVariantId
                                AND v.automation_rule_id = r.id
                                AND v.active = TRUE
                                AND CAST(v.reply_message AS BINARY) =
                                    CAST(:replyMessage AS BINARY)
                        ))
                    OR
                    (:dmCardId IS NOT NULL
                        AND :replyVariantId IS NULL
                        AND :dmCardPayload IS NOT NULL
                        AND EXISTS (
                            SELECT 1
                            FROM automation_dm_cards c
                            WHERE c.id = :dmCardId
                                AND c.automation_rule_id = r.id
                                AND c.active = TRUE
                                AND CAST(c.title AS BINARY) =
                                    CAST(:replyMessage AS BINARY)
                        ))
                )
            """, nativeQuery = true)
    int insertDelivery(
            @Param("eventId") Long eventId,
            @Param("ruleId") Long ruleId,
            @Param("replyVariantId") Long replyVariantId,
            @Param("dmCardId") Long dmCardId,
            @Param("replyMessage") String replyMessage,
            @Param("dmCardPayload") String dmCardPayload
    );

    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE message_deliveries
            SET status = 'PROCESSING',
                attempt_count = attempt_count + 1
            WHERE id = :deliveryId
                AND status = 'PENDING'
                AND attempt_count = 0
                AND user_id IS NOT NULL
                AND instagram_account_id IS NOT NULL
                AND webhook_event_id IS NOT NULL
                AND automation_rule_id IS NOT NULL
            """, nativeQuery = true)
    int claimPendingDelivery(
            @Param("deliveryId") Long deliveryId
    );

    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE message_deliveries
            SET status = 'SENT',
                meta_message_id = :messageId,
                meta_recipient_id = :recipientId,
                sent_at = CURRENT_TIMESTAMP,
                error_code = NULL
            WHERE id = :deliveryId
                AND status = 'PROCESSING'
                AND attempt_count = 1
            """, nativeQuery = true)
    int markDeliverySent(
            @Param("deliveryId") Long deliveryId,
            @Param("messageId") String messageId,
            @Param("recipientId") String recipientId
    );

    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE message_deliveries
            SET status = 'AWAITING_FOLLOW',
                meta_message_id = :messageId,
                meta_recipient_id = :recipientId,
                error_code = NULL
            WHERE id = :deliveryId
                AND status = 'PROCESSING'
                AND attempt_count = 1
            """, nativeQuery = true)
    int markDeliveryAwaitingFollow(
            @Param("deliveryId") Long deliveryId,
            @Param("messageId") String messageId,
            @Param("recipientId") String recipientId
    );

    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE message_deliveries
            SET status = 'SENT',
                meta_message_id = :messageId,
                meta_recipient_id = :recipientId,
                sent_at = CURRENT_TIMESTAMP,
                error_code = NULL
            WHERE id = :deliveryId
                AND status = 'AWAITING_FOLLOW'
            """, nativeQuery = true)
    int markAwaitingFollowSent(
            @Param("deliveryId") Long deliveryId,
            @Param("messageId") String messageId,
            @Param("recipientId") String recipientId
    );

    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE message_deliveries
            SET status = :status,
                error_code = :errorCode
            WHERE id = :deliveryId
                AND status = 'PROCESSING'
                AND attempt_count = 1
                AND :status IN (
                    'FAILED', 'SKIPPED', 'UNKNOWN'
                )
            """, nativeQuery = true)
    int markDeliveryUnsuccessful(
            @Param("deliveryId") Long deliveryId,
            @Param("status") String status,
            @Param("errorCode") String errorCode
    );

    @Modifying(clearAutomatically = true)
    @Query(value = """
            DELETE FROM message_deliveries
            WHERE id = :deliveryId
                AND status = 'PROCESSING'
                AND attempt_count = 1
            """, nativeQuery = true)
    int releaseRateLimitedDelivery(
            @Param("deliveryId") Long deliveryId
    );

    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE message_deliveries
            SET status = 'SKIPPED',
                error_code = :errorCode
            WHERE id = :deliveryId
                AND status = 'PENDING'
                AND attempt_count = 0
            """, nativeQuery = true)
    int skipPendingDelivery(
            @Param("deliveryId") Long deliveryId,
            @Param("errorCode") String errorCode
    );
    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM message_deliveries
            WHERE status IN ('SENT', 'FAILED', 'SKIPPED')
              AND created_at < TIMESTAMPADD(DAY, -:retentionDays, CURRENT_TIMESTAMP)
            LIMIT :batchSize
            """, nativeQuery = true)
    int deleteExpiredTerminalDeliveries(
            @Param("retentionDays") int retentionDays,
            @Param("batchSize") int batchSize
    );
}
