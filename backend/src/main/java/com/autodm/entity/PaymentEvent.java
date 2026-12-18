package com.autodm.entity;

import com.autodm.enums.PaymentEventProcessingStatus;
import com.autodm.enums.PaymentEventVerificationStatus;
import com.autodm.enums.PaymentProvider;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "payment_events",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_payment_events_provider_event",
                        columnNames = {"provider", "provider_event_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_payment_events_transaction_received",
                        columnList = "payment_transaction_id, received_at"
                ),
                @Index(
                        name = "idx_payment_events_processing",
                        columnList = "processing_status, verification_status, received_at"
                )
        }
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "payment_transaction_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_events_transaction")
    )
    private PaymentTransaction paymentTransaction;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 10)
    private PaymentProvider provider;

    @Column(name = "provider_event_id", nullable = false, length = 255)
    private String providerEventId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false, length = 12)
    @Setter
    private PaymentEventProcessingStatus processingStatus = PaymentEventProcessingStatus.RECEIVED;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 10)
    @Setter
    private PaymentEventVerificationStatus verificationStatus = PaymentEventVerificationStatus.PENDING;

    @Column(name = "received_at", nullable = false, insertable = false, updatable = false)
    private Instant receivedAt;

    @Column(name = "verified_at")
    @Setter
    private Instant verifiedAt;

    @Column(name = "processed_at")
    @Setter
    private Instant processedAt;
}
