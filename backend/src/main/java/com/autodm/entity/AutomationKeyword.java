package com.autodm.entity;

import com.autodm.enums.MatchType;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "automation_keywords",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_automation_keyword_rule_value",
                        columnNames = {"automation_rule_id", "keyword", "match_type"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AutomationKeyword {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "automation_rule_id", nullable = false)
    private AutomationRule automationRule;

    @Column(name = "keyword", nullable = false, length = 255)
    private String keyword;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false, length = 30)
    private MatchType matchType = MatchType.EXACT;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private Instant createdAt;
}
