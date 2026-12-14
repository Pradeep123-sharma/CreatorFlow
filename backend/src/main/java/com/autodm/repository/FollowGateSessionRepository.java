package com.autodm.repository;

import com.autodm.entity.FollowGateSession;
import com.autodm.enums.FollowGateStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface FollowGateSessionRepository extends JpaRepository<FollowGateSession, Long> {

    @EntityGraph(attributePaths = {"user", "instagramAccount", "automationRule", "messageDelivery"})
    Optional<FollowGateSession> findByGateToken(String gateToken);

    @EntityGraph(attributePaths = {"user", "instagramAccount", "automationRule", "messageDelivery"})
    @Query("""
            SELECT s FROM FollowGateSession s
            WHERE (s.igAccountId = :igAccountId OR s.igAccountId = :recipientId)
              AND (s.recipientIgId = :senderId OR s.commenterId = :senderId)
              AND s.status = :status
            ORDER BY s.createdAt DESC, s.id DESC
            """)
    List<FollowGateSession> findPendingSessionsForUser(
            @Param("igAccountId") String igAccountId,
            @Param("recipientId") String recipientId,
            @Param("senderId") String senderId,
            @Param("status") FollowGateStatus status
    );

    Optional<FollowGateSession> findByMessageDelivery_Id(Long deliveryId);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE follow_gate_sessions
            SET status = 'EXPIRED'
            WHERE status = 'PENDING_FOLLOW'
              AND expires_at < CURRENT_TIMESTAMP
            LIMIT :batchSize
            """, nativeQuery = true)
    int expireOverdueSessions(@Param("batchSize") int batchSize);

    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM follow_gate_sessions
            WHERE status IN ('UNLOCKED', 'EXPIRED')
              AND expires_at < TIMESTAMPADD(DAY, -:retentionDays, CURRENT_TIMESTAMP)
            LIMIT :batchSize
            """, nativeQuery = true)
    int deleteExpiredSessions(
            @Param("retentionDays") int retentionDays,
            @Param("batchSize") int batchSize
    );
}
