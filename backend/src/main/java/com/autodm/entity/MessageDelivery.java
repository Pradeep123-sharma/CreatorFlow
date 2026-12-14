
package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import com.autodm.enums.MessageDeliveryStatus;

@Entity
@Table(
        name = "message_deliveries",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_delivery_account_comment",
                        columnNames = {
                                "ig_account_id",
                                "comment_id"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_delivery_status_created",
                        columnList = "status, created_at"
                ),
                @Index(
                        name = "idx_delivery_user_created",
                        columnList = "user_id, created_at"
                ),
                @Index(
                        name = "idx_delivery_account",
                        columnList = "instagram_account_id"
                )
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "webhook_event_id")
    private InstagramWebhookEvent webhookEvent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instagram_account_id")
    private InstagramAccount instagramAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "automation_rule_id")
    private AutomationRule automationRule;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_variant_id")
    private AutomationReplyVariant replyVariant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dm_card_id")
    private AutomationDmCard dmCard;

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
            name = "reply_message",
            nullable = false,
            columnDefinition = "TEXT"
    )
    private String replyMessage;

    @Column(
            name = "dm_card_payload",
            columnDefinition = "TEXT"
    )
    private String dmCardPayload;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MessageDeliveryStatus status =
            MessageDeliveryStatus.PENDING;

    @Builder.Default
    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    @Column(name = "meta_message_id", length = 255)
    private String metaMessageId;

    @Column(name = "meta_recipient_id", length = 100)
    private String metaRecipientId;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(
            name = "updated_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant updatedAt;

    @Column(name = "sent_at")
    private Instant sentAt;
}
