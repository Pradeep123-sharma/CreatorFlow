package com.autodm.repository;

import com.autodm.entity.MonthlyDmUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MonthlyDmUsageRepository extends JpaRepository<MonthlyDmUsage, Long> {

    List<MonthlyDmUsage> findAllByUserIdAndUsageMonth(Long userId, String usageMonth);

    Optional<MonthlyDmUsage> findByInstagramAccountIdAndUsageMonth(Long instagramAccountId, String usageMonth);

    @Query("""
            SELECT COALESCE(SUM(u.sentCount), 0)
            FROM MonthlyDmUsage u
            WHERE u.userId = :userId
              AND u.usageMonth = :usageMonth
            """)
    long sumSentCountByUserIdAndUsageMonth(
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth
    );

    @Query("""
            SELECT COALESCE(SUM(u.sentCount), 0)
            FROM MonthlyDmUsage u
            WHERE u.usageMonth = :usageMonth
            """)
    long sumSentCountByUsageMonth(@Param("usageMonth") String usageMonth);

    @Query("""
            SELECT u.userId AS userId, COALESCE(SUM(u.sentCount), 0) AS totalSent
            FROM MonthlyDmUsage u
            WHERE u.userId IN :userIds
              AND u.usageMonth = :usageMonth
            GROUP BY u.userId
            """)
    List<UserMonthlySentProjection> sumSentCountByUserIdsAndUsageMonth(
            @Param("userIds") Collection<Long> userIds,
            @Param("usageMonth") String usageMonth
    );

    interface UserMonthlySentProjection {
        Long getUserId();
        long getTotalSent();
    }

    @Query(value = """
            SELECT d.user_id
            FROM message_deliveries d
            WHERE d.id = :deliveryId
            """, nativeQuery = true)
    Optional<Long> findUserIdByDeliveryId(@Param("deliveryId") Long deliveryId);

    @Modifying
    @Query(value = """
            INSERT INTO monthly_dm_usage (user_id, instagram_account_id, ig_user_id, usage_month, sent_count)
            SELECT d.user_id, d.instagram_account_id, a.ig_user_id, :usageMonth, 1
            FROM message_deliveries d
            JOIN instagram_accounts a ON a.id = d.instagram_account_id
            WHERE d.id = :deliveryId
              AND d.user_id IS NOT NULL
              AND d.instagram_account_id IS NOT NULL
            ON DUPLICATE KEY UPDATE
                instagram_account_id = VALUES(instagram_account_id),
                ig_user_id = COALESCE(monthly_dm_usage.ig_user_id, VALUES(ig_user_id)),
                sent_count = monthly_dm_usage.sent_count + 1
            """, nativeQuery = true)
    int incrementForDelivery(
            @Param("deliveryId") Long deliveryId,
            @Param("usageMonth") String usageMonth
    );

    @Modifying
    @Query(value = """
            INSERT INTO monthly_dm_usage (user_id, instagram_account_id, ig_user_id, usage_month, sent_count)
            SELECT :userId, a.id, a.ig_user_id, :usageMonth, 1
            FROM instagram_accounts a
            WHERE a.id = :instagramAccountId
              AND a.user_id = :userId
            ON DUPLICATE KEY UPDATE
                instagram_account_id = VALUES(instagram_account_id),
                ig_user_id = COALESCE(monthly_dm_usage.ig_user_id, VALUES(ig_user_id)),
                sent_count = monthly_dm_usage.sent_count + 1
            """, nativeQuery = true)
    int incrementForAccount(
            @Param("userId") Long userId,
            @Param("instagramAccountId") Long instagramAccountId,
            @Param("usageMonth") String usageMonth
    );

    @Modifying
    @Query(value = """
            UPDATE monthly_dm_usage
            SET instagram_account_id = :instagramAccountId
            WHERE user_id = :userId
              AND ig_user_id = :igUserId
              AND (instagram_account_id IS NULL OR instagram_account_id <> :instagramAccountId)
            """, nativeQuery = true)
    int relinkAccountUsage(
            @Param("userId") Long userId,
            @Param("igUserId") String igUserId,
            @Param("instagramAccountId") Long instagramAccountId
    );
}
