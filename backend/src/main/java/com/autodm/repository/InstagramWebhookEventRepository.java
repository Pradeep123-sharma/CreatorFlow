
package com.autodm.repository;

import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.enums.WebhookEventStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface InstagramWebhookEventRepository
        extends JpaRepository<InstagramWebhookEvent, Long> {

    @Query(value = """
        SELECT id
        FROM instagram_webhook_events FORCE INDEX (idx_webhook_claimable)
        WHERE status = 'PENDING'
          AND (next_attempt_at IS NULL OR next_attempt_at <= CURRENT_TIMESTAMP)
          AND (locked_until IS NULL OR locked_until < CURRENT_TIMESTAMP)
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<Long> findClaimablePendingEventIds(@Param("batchSize") int batchSize);

    @Modifying
    @Query(value = """
        UPDATE instagram_webhook_events
        SET locked_until = TIMESTAMPADD(SECOND, :leaseSeconds, CURRENT_TIMESTAMP),
            locked_by = :workerId
        WHERE id IN (:eventIds)
          AND status = 'PENDING'
        """, nativeQuery = true)
    int leaseEvents(
            @Param("eventIds") List<Long> eventIds,
            @Param("leaseSeconds") int leaseSeconds,
            @Param("workerId") String workerId
    );

    @Query(value = """
        SELECT retry_count
        FROM instagram_webhook_events
        WHERE id = :eventId
        """, nativeQuery = true)
    Integer findRetryCountById(@Param("eventId") Long eventId);

    @Transactional
    @Modifying
    @Query(value = """
        UPDATE instagram_webhook_events
        SET retry_count = retry_count + 1,
            next_attempt_at = TIMESTAMPADD(SECOND, :delaySeconds, CURRENT_TIMESTAMP),
            locked_until = NULL,
            locked_by = NULL,
            last_error_code = :errorCode
        WHERE id = :eventId
          AND status = 'PENDING'
          AND retry_count < :maxRetries
        """, nativeQuery = true)
    int scheduleRetry(
            @Param("eventId") Long eventId,
            @Param("delaySeconds") int delaySeconds,
            @Param("errorCode") String errorCode,
            @Param("maxRetries") int maxRetries
    );

    @Transactional
    @Modifying
    @Query(value = """
        UPDATE instagram_webhook_events
        SET status = :status,
            processed_at = CURRENT_TIMESTAMP,
            locked_until = NULL,
            locked_by = NULL,
            next_attempt_at = NULL
        WHERE id = :eventId
          AND status = 'PENDING'
        """, nativeQuery = true)
    int completeEvent(
            @Param("eventId") Long eventId,
            @Param("status") String status
    );

    @Transactional
    @Modifying
    @Query(value = """
        DELETE FROM instagram_webhook_events
        WHERE status IN ('PROCESSED', 'SKIPPED', 'FAILED')
          AND processed_at IS NOT NULL
          AND processed_at < TIMESTAMPADD(DAY, -:retentionDays, CURRENT_TIMESTAMP)
        LIMIT :batchSize
        """, nativeQuery = true)
    int deleteExpiredTerminalEvents(
            @Param("retentionDays") int retentionDays,
            @Param("batchSize") int batchSize
    );

    long countByUser_IdAndStatus(Long userId, WebhookEventStatus status);

    @Query("""
        SELECT e.status AS status, COUNT(e) AS total
        FROM InstagramWebhookEvent e
        WHERE e.user.id = :userId
        GROUP BY e.status
        """)
    List<StatusCountProjection> countGroupedByStatusForUser(@Param("userId") Long userId);

    interface StatusCountProjection {
        WebhookEventStatus getStatus();
        long getTotal();
    }
}
