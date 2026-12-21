package com.autodm.entity;

import com.autodm.enums.BillingInterval;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(
        name = "payment_transactions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_payment_transactions_merchant_id",
                        columnNames = "merchant_transaction_id"
                ),
                @UniqueConstraint(
                        name = "uq_payment_transactions_user_idempotency",
                        columnNames = {"user_id", "idempotency_key"}
                ),
                @UniqueConstraint(
                        name = "uq_payment_transactions_provider_reference",
                        columnNames = {"provider", "provider_transaction_reference"}
                ),
                @UniqueConstraint(
                        name = "uq_payment_transactions_receipt_number",
                        columnNames = "receipt_number"
                )
        },
        indexes = {
                @Index(name = "idx_payment_transactions_user_created", columnList = "user_id, created_at"),
                @Index(name = "idx_payment_transactions_plan", columnList = "plan_id"),
                @Index(name = "idx_payment_transactions_status_created", columnList = "status, created_at"),
                @Index(name = "idx_payment_transactions_subscription", columnList = "activated_subscription_id")
        }
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "merchant_transaction_id", nullable = false, length = 100)
    private String merchantTransactionId;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_transactions_user")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "plan_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_transactions_plan")
    )
    private SubscriptionPlan plan;

    @Column(name = "plan_name_snapshot", nullable = false, length = 100)
    private String planNameSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 10)
    private PaymentProvider provider;

    @Enumerated(EnumType.STRING)
    @Column(name = "payu_environment", length = 16)
    @Setter
    private PayuEnvironment payuEnvironment;

    @Column(name = "amount_minor", nullable = false)
    private Long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "price_minor_snapshot", nullable = false)
    private Long priceMinorSnapshot;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_snapshot", nullable = false, length = 3)
    private String currencySnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_interval_snapshot", nullable = false, length = 10)
    private BillingInterval billingIntervalSnapshot;

    @Column(name = "billing_interval_count_snapshot", nullable = false)
    private int billingIntervalCountSnapshot;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    @Setter
    private PaymentStatus status = PaymentStatus.CREATED;

    @Column(name = "provider_transaction_reference", length = 255)
    @Setter
    private String providerTransactionReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "activated_subscription_id",
            foreignKey = @ForeignKey(name = "fk_payment_transactions_subscription")
    )
    @Setter
    private UserSubscription activatedSubscription;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    @Setter
    private Instant completedAt;

    @Column(name = "receipt_number", length = 64)
    @Setter
    private String receiptNumber;

    @Column(name = "billing_email_snapshot", length = 255)
    private String billingEmailSnapshot;
}
