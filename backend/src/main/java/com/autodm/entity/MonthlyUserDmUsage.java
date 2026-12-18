package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "monthly_user_dm_usage",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_monthly_user_dm_usage_user_month",
                        columnNames = {"user_id", "usage_month"}
                )
        },
        indexes = {
                @Index(name = "idx_monthly_user_dm_usage_month", columnList = "usage_month")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyUserDmUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "usage_month", nullable = false, length = 7)
    private String usageMonth;

    @Column(name = "used_count", nullable = false)
    private long usedCount;

    @Column(name = "reserved_count", nullable = false)
    private long reservedCount;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;
}
