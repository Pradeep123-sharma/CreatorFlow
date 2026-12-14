package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "monthly_dm_usage_alerts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_usage_alert_user_month_threshold",
                        columnNames = {"user_id", "usage_month", "threshold_percent"}
                )
        },
        indexes = {
                @Index(name = "idx_usage_alert_sent_at", columnList = "sent_at")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyDmUsageAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "usage_month", nullable = false, length = 7)
    private String usageMonth;

    @Column(name = "threshold_percent", nullable = false)
    private int thresholdPercent;

    @Column(name = "sent_count_at_alert", nullable = false)
    private long sentCountAtAlert;

    @Column(name = "monthly_limit", nullable = false)
    private long monthlyLimit;

    @Column(name = "sent_at", nullable = false, insertable = false, updatable = false)
    private Instant sentAt;
}
