package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "instagram_accounts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InstagramAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "ig_user_id", nullable = false,
            unique = true, length = 100)
    private String igUserId;

    @Column(name = "meta_user_id", length = 100)
    private String metaUserId;

    @Column(nullable = false)
    private String username;

    @Column(name = "encrypted_access_token",
            nullable = false, columnDefinition = "TEXT")
    private String encryptedAccessToken;

    @Column(name = "token_expires_at")
    private Instant tokenExpiresAt;

    @Column(name = "token_refresh_attempted_at")
    private Instant tokenRefreshAttemptedAt;

    @Column(name = "token_refresh_error", length = 255)
    private String tokenRefreshError;

    @Column(name = "expiry_alert_sent_for_expiry")
    private Instant expiryAlertSentForExpiry;

    @Column(name = "created_at", nullable = false,
            insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false,
            insertable = false, updatable = false)
    private Instant updatedAt;
}