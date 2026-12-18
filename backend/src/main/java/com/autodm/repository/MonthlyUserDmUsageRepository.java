package com.autodm.repository;

import com.autodm.entity.MonthlyUserDmUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MonthlyUserDmUsageRepository extends JpaRepository<MonthlyUserDmUsage, Long> {

    Optional<MonthlyUserDmUsage> findByUserIdAndUsageMonth(Long userId, String usageMonth);

    @Modifying
    @Query(value = """
            INSERT INTO monthly_user_dm_usage (user_id, usage_month)
            VALUES (:userId, :usageMonth)
            ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id)
            """, nativeQuery = true)
    int ensureCounter(
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth
    );

    @Modifying
    @Query(value = """
            UPDATE monthly_user_dm_usage
            SET reserved_count = reserved_count + 1
            WHERE user_id = :userId
              AND usage_month = :usageMonth
              AND used_count < :quotaLimit
              AND reserved_count < :quotaLimit - used_count
            """, nativeQuery = true)
    int reserveOne(
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth,
            @Param("quotaLimit") long quotaLimit
    );

    @Modifying
    @Query(value = """
            UPDATE monthly_user_dm_usage
            SET used_count = used_count + 1,
                reserved_count = reserved_count - 1
            WHERE user_id = :userId
              AND usage_month = :usageMonth
              AND reserved_count > 0
            """, nativeQuery = true)
    int commitOne(
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth
    );

    @Modifying
    @Query(value = """
            UPDATE monthly_user_dm_usage
            SET reserved_count = reserved_count - 1
            WHERE user_id = :userId
              AND usage_month = :usageMonth
              AND reserved_count > 0
            """, nativeQuery = true)
    int releaseOne(
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth
    );
}
