package com.autodm.entity;

import com.autodm.enums.BillingInterval;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(
        name = "subscription_plans",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_subscription_plans_name",
                        columnNames = "name"
                ),
                @UniqueConstraint(
                        name = "uq_subscription_plans_code",
                        columnNames = "code"
                )
        },
        indexes = {
                @Index(name = "idx_subscription_plans_published", columnList = "is_published"),
                @Index(name = "idx_subscription_plans_published_active", columnList = "is_published, is_active")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "price_minor", nullable = false)
    private Long priceMinor;

    @Column(name = "reference_price_minor")
    private Long referencePriceMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_interval", nullable = false, length = 10)
    private BillingInterval billingInterval;

    @Builder.Default
    @Column(name = "billing_interval_count", nullable = false)
    private int billingIntervalCount = 1;

    @Column(name = "is_published", nullable = false)
    private boolean published;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Builder.Default
    @Column(name = "is_enterprise", nullable = false)
    private boolean enterprise = false;

    @Column(name = "badge_text", length = 50)
    private String badgeText;

    @Column(name = "enterprise_limits", columnDefinition = "TEXT")
    private String enterpriseLimits;

    @Column(name = "is_default", nullable = false)
    private boolean defaultPlan;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;
}
