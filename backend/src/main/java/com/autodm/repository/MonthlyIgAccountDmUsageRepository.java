package com.autodm.repository;

import com.autodm.entity.MonthlyIgAccountDmUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MonthlyIgAccountDmUsageRepository extends JpaRepository<MonthlyIgAccountDmUsage, Long> {

    Optional<MonthlyIgAccountDmUsage> findByIgUserIdAndUsageMonth(String igUserId, String usageMonth);

    @Modifying
    @Query(value = """
            INSERT INTO monthly_ig_account_dm_usage (ig_user_id, usage_month)
            VALUES (:igUserId, :usageMonth)
            ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id)
            """, nativeQuery = true)
    int ensureCounter(
            @Param("igUserId") String igUserId,
            @Param("usageMonth") String usageMonth
    );

    @Modifying
    @Query(value = """
            UPDATE monthly_ig_account_dm_usage
            SET reserved_count = reserved_count + 1
            WHERE ig_user_id = :igUserId
              AND usage_month = :usageMonth
              AND used_count < :quotaLimit
              AND reserved_count < :quotaLimit - used_count
            """, nativeQuery = true)
    int reserveOne(
            @Param("igUserId") String igUserId,
            @Param("usageMonth") String usageMonth,
            @Param("quotaLimit") long quotaLimit
    );

    @Modifying
    @Query(value = """
            UPDATE monthly_ig_account_dm_usage
            SET used_count = used_count + 1,
                reserved_count = reserved_count - 1
            WHERE ig_user_id = :igUserId
              AND usage_month = :usageMonth
              AND reserved_count > 0
            """, nativeQuery = true)
    int commitOne(
            @Param("igUserId") String igUserId,
            @Param("usageMonth") String usageMonth
    );

    @Modifying
    @Query(value = """
            UPDATE monthly_ig_account_dm_usage
            SET reserved_count = reserved_count - 1
            WHERE ig_user_id = :igUserId
              AND usage_month = :usageMonth
              AND reserved_count > 0
            """, nativeQuery = true)
    int releaseOne(
            @Param("igUserId") String igUserId,
            @Param("usageMonth") String usageMonth
    );
}
