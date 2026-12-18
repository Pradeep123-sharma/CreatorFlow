package com.autodm.entity;

import com.autodm.enums.QuotaReservationStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "delivery_quota_reservations",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_delivery_quota_reservations_event",
                        columnNames = "webhook_event_id"
                ),
                @UniqueConstraint(
                        name = "uq_delivery_quota_reservations_delivery",
                        columnNames = "latest_delivery_id"
                )
        },
        indexes = {
                @Index(name = "idx_delivery_quota_reservations_user_month",
                        columnList = "user_id, usage_month, status"),
                @Index(name = "idx_delivery_quota_reservations_status_updated",
                        columnList = "status, updated_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryQuotaReservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "webhook_event_id", nullable = false)
    private Long webhookEventId;

    @Column(name = "latest_delivery_id")
    private Long latestDeliveryId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "usage_month", nullable = false, length = 7)
    private String usageMonth;

    @Column(name = "ig_user_id", length = 100)
    private String igUserId;

    @Column(name = "ig_reserved", nullable = false)
    private boolean igReserved;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private QuotaReservationStatus status;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;
}
