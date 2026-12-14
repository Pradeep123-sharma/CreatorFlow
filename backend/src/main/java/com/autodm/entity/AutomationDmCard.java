package com.autodm.entity;

import com.autodm.enums.DmCardTemplateType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "automation_dm_cards",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_dm_card_rule",
                        columnNames = {"automation_rule_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AutomationDmCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "automation_rule_id", nullable = false, unique = true)
    private AutomationRule automationRule;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "template_type", nullable = false, length = 30)
    private DmCardTemplateType templateType = DmCardTemplateType.GENERIC;

    @Column(name = "title", nullable = false, length = 640)
    private String title;

    @Column(name = "subtitle", length = 255)
    private String subtitle;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "default_action_url", length = 2048)
    private String defaultActionUrl;

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Builder.Default
    @OneToMany(
            mappedBy = "dmCard",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("position ASC, id ASC")
    @BatchSize(size = 100)
    private List<DmCardButton> buttons = new ArrayList<>();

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

    public void replaceButtons(List<DmCardButton> newButtons) {
        if (this.buttons == null) {
            this.buttons = new ArrayList<>();
        }
        this.buttons.clear();
        if (newButtons == null) {
            return;
        }
        for (DmCardButton button : newButtons) {
            button.setDmCard(this);
            this.buttons.add(button);
        }
    }
}
