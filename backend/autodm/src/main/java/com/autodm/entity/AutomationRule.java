
package com.autodm.entity;

import com.autodm.enums.MatchType;

import jakarta.persistence.*;

import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "automation_rules",
        indexes = {
                @Index(
                        name = "idx_automation_account_active",
                        columnList = "instagram_account_id, active, priority"
                ),
                @Index(
                        name = "idx_automation_account_media",
                        columnList = "instagram_account_id, media_id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AutomationRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(
            fetch = FetchType.LAZY,
            optional = false
    )
    @JoinColumn(
            name = "instagram_account_id",
            nullable = false
    )
    private InstagramAccount instagramAccount;

    @Column(
            name = "name",
            nullable = false,
            length = 150
    )
    private String name;

    @Column(
            name = "keyword",
            nullable = false,
            length = 255
    )
    private String keyword;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(
            name = "match_type",
            nullable = false,
            length = 30
    )
    private MatchType matchType = MatchType.EXACT;

    @Column(
            name = "media_id",
            length = 100
    )
    private String mediaId;

    @Column(
            name = "reply_message",
            nullable = false,
            columnDefinition = "TEXT"
    )
    private String replyMessage;

    @Builder.Default
    @Column(
            name = "active",
            nullable = false
    )
    private boolean active = true;

    @Builder.Default
    @Column(
            name = "priority",
            nullable = false
    )
    private int priority = 100;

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
}
