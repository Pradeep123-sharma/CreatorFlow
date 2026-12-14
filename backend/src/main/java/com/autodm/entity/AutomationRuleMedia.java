package com.autodm.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "automation_rule_media",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_automation_rule_media_value",
                        columnNames = {"automation_rule_id", "media_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_automation_rule_media_media",
                        columnList = "media_id, automation_rule_id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AutomationRuleMedia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "automation_rule_id", nullable = false)
    private AutomationRule automationRule;

    @Column(name = "media_id", nullable = false, length = 100)
    private String mediaId;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;
}
