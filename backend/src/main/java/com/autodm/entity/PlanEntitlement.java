package com.autodm.entity;

import com.autodm.enums.EntitlementType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "plan_entitlements",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_plan_entitlements_plan_key",
                        columnNames = {"plan_id", "entitlement_key"}
                )
        },
        indexes = {
                @Index(name = "idx_plan_entitlements_plan", columnList = "plan_id")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlanEntitlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "plan_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_plan_entitlements_plan")
    )
    private SubscriptionPlan plan;

    @Column(name = "entitlement_key", nullable = false, length = 100)
    private String entitlementKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "entitlement_type", nullable = false, length = 10)
    private EntitlementType entitlementType;

    @Column(name = "boolean_value")
    private Boolean booleanValue;

    @Column(name = "numeric_value")
    private Long numericValue;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;
}
