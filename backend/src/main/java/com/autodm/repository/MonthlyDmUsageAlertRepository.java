package com.autodm.repository;

import com.autodm.entity.MonthlyDmUsageAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface MonthlyDmUsageAlertRepository extends JpaRepository<MonthlyDmUsageAlert, Long> {

    boolean existsByUserIdAndUsageMonthAndThresholdPercent(
            Long userId,
            String usageMonth,
            int thresholdPercent
    );

    @Modifying
    @Query(value = """
            INSERT IGNORE INTO monthly_dm_usage_alerts (
                user_id,
                usage_month,
                threshold_percent,
                sent_count_at_alert,
                monthly_limit
            )
            VALUES (:userId, :usageMonth, :thresholdPercent, :sentCount, :monthlyLimit)
            """, nativeQuery = true)
    int claimThresholdAlert(
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth,
            @Param("thresholdPercent") int thresholdPercent,
            @Param("sentCount") long sentCount,
            @Param("monthlyLimit") long monthlyLimit
    );

    @Modifying
    @Query(value = """
            DELETE FROM monthly_dm_usage_alerts
            WHERE user_id = :userId
              AND usage_month = :usageMonth
              AND threshold_percent = :thresholdPercent
            """, nativeQuery = true)
    int deleteClaim(
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth,
            @Param("thresholdPercent") int thresholdPercent
    );

    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM monthly_dm_usage_alerts
            WHERE sent_at < TIMESTAMPADD(DAY, -:retentionDays, CURRENT_TIMESTAMP)
            LIMIT :batchSize
            """, nativeQuery = true)
    int deleteExpiredAlerts(
            @Param("retentionDays") int retentionDays,
            @Param("batchSize") int batchSize
    );
}
