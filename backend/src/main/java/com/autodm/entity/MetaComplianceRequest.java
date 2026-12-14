package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "meta_compliance_requests",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_meta_compliance_code", columnNames = "confirmation_code")
        },
        indexes = {
                @Index(name = "idx_meta_compliance_user", columnList = "meta_user_id"),
                @Index(name = "idx_meta_compliance_requested_at", columnList = "requested_at")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MetaComplianceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_type", nullable = false, length = 30)
    private String requestType;

    @Column(name = "meta_user_id", nullable = false, length = 100)
    private String metaUserId;

    @Column(name = "confirmation_code", nullable = false, length = 64)
    private String confirmationCode;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Builder.Default
    @Column(name = "accounts_affected", nullable = false)
    private int accountsAffected = 0;

    @Column(name = "details", length = 500)
    private String details;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "completed_at")
    private Instant completedAt;
}
