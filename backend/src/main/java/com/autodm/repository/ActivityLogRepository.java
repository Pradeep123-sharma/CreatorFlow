package com.autodm.repository;

import com.autodm.entity.ActivityLog;
import com.autodm.enums.ActivityEventType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    @Query("""
            SELECT a
            FROM ActivityLog a
            WHERE a.userId = :userId
              AND (:accountId IS NULL OR a.instagramAccountId = :accountId)
              AND (:eventType IS NULL OR a.eventType = :eventType)
            ORDER BY a.id DESC
            """)
    List<ActivityLog> findRecentForUser(
            @Param("userId") Long userId,
            @Param("accountId") Long accountId,
            @Param("eventType") ActivityEventType eventType,
            Pageable pageable
    );

    @Query("""
            SELECT a
            FROM ActivityLog a
            WHERE a.userId = :userId
              AND a.id > :sinceId
              AND (:accountId IS NULL OR a.instagramAccountId = :accountId)
              AND (:eventType IS NULL OR a.eventType = :eventType)
            ORDER BY a.id DESC
            """)
    List<ActivityLog> findSinceForUser(
            @Param("userId") Long userId,
            @Param("sinceId") Long sinceId,
            @Param("accountId") Long accountId,
            @Param("eventType") ActivityEventType eventType,
            Pageable pageable
    );

    @Query("SELECT COALESCE(MAX(a.id), 0) FROM ActivityLog a WHERE a.userId = :userId")
    long findMaxIdForUser(@Param("userId") Long userId);

    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM activity_logs
            WHERE created_at < TIMESTAMPADD(DAY, -:retentionDays, CURRENT_TIMESTAMP)
            LIMIT :batchSize
            """, nativeQuery = true)
    int deleteExpiredActivityLogs(
            @Param("retentionDays") int retentionDays,
            @Param("batchSize") int batchSize
    );
}
