package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "monthly_dm_usage",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_monthly_dm_account_month",
                        columnNames = {"instagram_account_id", "usage_month"}
                ),
                @UniqueConstraint(
                        name = "uk_monthly_dm_user_ig_month",
                        columnNames = {"user_id", "ig_user_id", "usage_month"}
                )
        },
        indexes = {
                @Index(name = "idx_monthly_dm_user_month", columnList = "user_id, usage_month")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyDmUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "instagram_account_id")
    private Long instagramAccountId;

    @Column(name = "ig_user_id", length = 100)
    private String igUserId;

    @Column(name = "usage_month", nullable = false, length = 7)
    private String usageMonth;

    @Builder.Default
    @Column(name = "sent_count", nullable = false)
    private long sentCount = 0L;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(
            name = "updated_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant updatedAt;
}
