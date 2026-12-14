package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "automation_reply_variants",
        indexes = {
                @Index(
                        name = "idx_reply_variants_rule_active_pos",
                        columnList = "automation_rule_id, active, position, id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AutomationReplyVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "automation_rule_id", nullable = false)
    private AutomationRule automationRule;

    @Column(
            name = "reply_message",
            nullable = false,
            columnDefinition = "TEXT"
    )
    private String replyMessage;

    @Builder.Default
    @Column(name = "weight", nullable = false)
    private int weight = 1;

    @Builder.Default
    @Column(name = "position", nullable = false)
    private int position = 0;

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;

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
