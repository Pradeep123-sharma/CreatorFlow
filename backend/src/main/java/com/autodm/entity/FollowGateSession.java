package com.autodm.entity;

import com.autodm.enums.FollowGateStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "follow_gate_sessions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_follow_gate_token", columnNames = "gate_token"),
                @UniqueConstraint(name = "uk_follow_gate_delivery", columnNames = "message_delivery_id")
        },
        indexes = {
                @Index(name = "idx_follow_gate_lookup", columnList = "ig_account_id, recipient_ig_id, status"),
                @Index(name = "idx_follow_gate_expires", columnList = "status, expires_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FollowGateSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gate_token", nullable = false, length = 64)
    private String gateToken;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instagram_account_id", nullable = false)
    private InstagramAccount instagramAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "automation_rule_id", nullable = false)
    private AutomationRule automationRule;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "webhook_event_id")
    private InstagramWebhookEvent webhookEvent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "message_delivery_id")
    private MessageDelivery messageDelivery;

    @Column(name = "ig_account_id", nullable = false, length = 100)
    private String igAccountId;

    @Column(name = "ig_username", nullable = false, length = 255)
    private String igUsername;

    @Column(name = "follow_button_title", length = 20)
    private String followButtonTitle;

    @Column(name = "done_button_title", length = 20)
    private String doneButtonTitle;

    @Column(name = "comment_id", nullable = false, length = 100)
    private String commentId;

    @Column(name = "commenter_id", nullable = false, length = 100)
    private String commenterId;

    @Column(name = "recipient_ig_id", length = 100)
    private String recipientIgId;

    @Column(name = "target_reply_message", nullable = false, columnDefinition = "TEXT")
    private String targetReplyMessage;

    @Column(name = "target_dm_card_payload", columnDefinition = "TEXT")
    private String targetDmCardPayload;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private FollowGateStatus status = FollowGateStatus.PENDING_FOLLOW;

    @Builder.Default
    @Column(name = "check_attempts", nullable = false)
    private int checkAttempts = 0;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "unlocked_at")
    private Instant unlockedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;
}
