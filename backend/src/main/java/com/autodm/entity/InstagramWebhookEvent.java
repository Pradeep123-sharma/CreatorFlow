
package com.autodm.entity;

import com.autodm.enums.WebhookEventStatus;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "instagram_webhook_events",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_webhook_account_comment",
                        columnNames = {
                                "instagram_account_id",
                                "comment_id"
                        }
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InstagramWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "instagram_account_id",
            nullable = false
    )
    private InstagramAccount instagramAccount;

    @Column(
            name = "ig_account_id",
            nullable = false,
            length = 100
    )
    private String igAccountId;

    @Column(
            name = "comment_id",
            nullable = false,
            length = 100
    )
    private String commentId;

    @Column(
            name = "comment_text",
            columnDefinition = "TEXT"
    )
    private String commentText;

    @Column(
            name = "commenter_id",
            length = 100
    )
    private String commenterId;

    @Column(
            name = "commenter_username",
            length = 255
    )
    private String commenterUsername;

    @Column(
            name = "media_id",
            nullable = false,
            length = 100
    )
    private String mediaId;

    @Column(name = "event_timestamp")
    private Long eventTimestamp;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(
            name = "status",
            nullable = false,
            length = 30
    )
    private WebhookEventStatus status =
            WebhookEventStatus.PENDING;

    @Builder.Default
    @Column(
            name = "retry_count",
            nullable = false
    )
    private int retryCount = 0;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "locked_by", length = 64)
    private String lockedBy;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error_code", length = 100)
    private String lastErrorCode;
}
