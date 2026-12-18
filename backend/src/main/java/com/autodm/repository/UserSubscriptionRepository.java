package com.autodm.repository;

import com.autodm.entity.UserSubscription;
import com.autodm.enums.SubscriptionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {

    List<UserSubscription> findAllByUser_IdOrderByCreatedAtDesc(Long userId);

    boolean existsByPlan_Id(Long planId);

    boolean existsByUser_Id(Long userId);

    List<UserSubscription> findAllByExpiresAtBefore(Instant cutoff);

    @Query("""
            SELECT s
            FROM UserSubscription s
            WHERE s.user.id = :userId
              AND s.status = :status
              AND s.startsAt <= :now
              AND (s.expiresAt IS NULL OR s.expiresAt > :now)
            ORDER BY s.startsAt DESC, s.id DESC
            """)
    List<UserSubscription> findCurrentByUserId(
            @Param("userId") Long userId,
            @Param("status") SubscriptionStatus status,
            @Param("now") Instant now
    );

    @Query("""
            SELECT s
            FROM UserSubscription s
            WHERE s.user.id = :userId
              AND s.status = com.autodm.enums.SubscriptionStatus.ACTIVE
              AND s.startsAt < :expiresAt
              AND (s.expiresAt IS NULL OR s.expiresAt > :startsAt)
            """)
    List<UserSubscription> findOverlappingActiveByUserId(
            @Param("userId") Long userId,
            @Param("startsAt") Instant startsAt,
            @Param("expiresAt") Instant expiresAt
    );

    @Query("""
            SELECT DISTINCT s.user.id
            FROM UserSubscription s
            WHERE s.status = com.autodm.enums.SubscriptionStatus.ACTIVE
              AND s.expiresAt <= :now
            """)
    List<Long> findActiveUserIdsExpiringAtOrBefore(@Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserSubscription s
            SET s.status = com.autodm.enums.SubscriptionStatus.EXPIRED
            WHERE s.status = com.autodm.enums.SubscriptionStatus.ACTIVE
              AND s.expiresAt <= :now
            """)
    int expireActiveSubscriptions(@Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE UserSubscription s
            SET s.status = com.autodm.enums.SubscriptionStatus.EXPIRED
            WHERE s.user.id = :userId
              AND s.status = com.autodm.enums.SubscriptionStatus.ACTIVE
              AND s.expiresAt <= :now
            """)
    int expireActiveSubscriptionsForUser(
            @Param("userId") Long userId,
            @Param("now") Instant now
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE UserSubscription s
            SET s.status = com.autodm.enums.SubscriptionStatus.CANCELED
            WHERE s.user.id = :userId
              AND s.status = com.autodm.enums.SubscriptionStatus.ACTIVE
            """)
    int cancelActiveSubscriptionsForUser(@Param("userId") Long userId);
    @Query("""
            SELECT COUNT(s) > 0
            FROM UserSubscription s
            WHERE s.user.id = :userId
              AND s.startsAt <= :atTime
              AND (s.expiresAt IS NULL OR s.expiresAt > :atTime)
            """)
    boolean existsSubscriptionCoveringTime(
            @Param("userId") Long userId,
            @Param("atTime") Instant atTime
    );
}
