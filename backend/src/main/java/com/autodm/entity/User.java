package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "full_name", length = 120)
    private String fullName;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "session_version", nullable = false)
    private long sessionVersion;

    public void revokeSessions() {
        sessionVersion++;
    }

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "pending_email")
    private String pendingEmail;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private UserRole role = UserRole.USER;

    @Column(name = "suspended", nullable = false)
    private boolean suspended;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @Column(name = "suspended_reason", length = 255)
    private String suspendedReason;

    @Column(name = "deleted", nullable = false)
    private boolean deleted;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "deletion_status", nullable = false, length = 20)
    private AccountDeletionStatus deletionStatus = AccountDeletionStatus.NONE;

    @Column(name = "created_at", nullable = false,
            insertable = false, updatable = false)
    private Instant createdAt;
}
