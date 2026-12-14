package com.autodm.entity;

import com.autodm.enums.ActivityEventType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "activity_logs",
        indexes = {
                @Index(name = "idx_activity_user_id", columnList = "user_id, id"),
                @Index(name = "idx_activity_account_id", columnList = "instagram_account_id, id"),
                @Index(name = "idx_activity_created_at", columnList = "created_at")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "instagram_account_id")
    private Long instagramAccountId;

    @Column(name = "automation_rule_id")
    private Long automationRuleId;

    @Column(name = "webhook_event_id")
    private Long webhookEventId;

    @Column(name = "ig_account_id", length = 100)
    private String igAccountId;

    @Column(name = "instagram_username", length = 255)
    private String instagramUsername;

    @Column(name = "comment_id", length = 100)
    private String commentId;

    @Column(name = "commenter_username", length = 255)
    private String commenterUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30)
    private ActivityEventType eventType;

    @Column(name = "rule_name", length = 255)
    private String ruleName;

    @Column(name = "comment_text", columnDefinition = "TEXT")
    private String commentText;

    @Column(name = "details", length = 500)
    private String details;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;
}
