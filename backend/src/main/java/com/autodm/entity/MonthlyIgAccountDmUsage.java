package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "monthly_ig_account_dm_usage",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_monthly_ig_account_dm_usage_ig_month",
                        columnNames = {"ig_user_id", "usage_month"}
                )
        },
        indexes = {
                @Index(name = "idx_monthly_ig_account_dm_usage_month", columnList = "usage_month")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyIgAccountDmUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ig_user_id", nullable = false, length = 100)
    private String igUserId;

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
