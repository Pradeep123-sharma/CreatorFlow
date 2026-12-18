package com.autodm.entity;

import com.autodm.enums.EntitlementType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "payment_entitlement_snapshots",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_payment_entitlement_snapshots_transaction_key",
                        columnNames = {"payment_transaction_id", "entitlement_key"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_payment_entitlement_snapshots_transaction",
                        columnList = "payment_transaction_id"
                )
        }
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentEntitlementSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "payment_transaction_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_entitlement_snapshots_transaction")
    )
    private PaymentTransaction paymentTransaction;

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
