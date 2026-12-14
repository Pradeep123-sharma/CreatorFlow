
package com.autodm.entity;

import jakarta.persistence.*;

import lombok.*;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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

    @Builder.Default
    @OneToMany(
            mappedBy = "automationRule",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("id ASC")
    private List<AutomationKeyword> keywords = new ArrayList<>();

    @Column(
            name = "media_id",
            length = 100
    )
    private String mediaId;

    @Builder.Default
    @OneToMany(
            mappedBy = "automationRule",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("id ASC")
    @BatchSize(size = 100)
    private List<AutomationRuleMedia> targetMedia = new ArrayList<>();

    @Builder.Default
    @OneToMany(
            mappedBy = "automationRule",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("position ASC, id ASC")
    @BatchSize(size = 100)
    private List<AutomationReplyVariant> replyVariants = new ArrayList<>();

    @Builder.Default
    @OneToMany(
            mappedBy = "automationRule",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("position ASC, id ASC")
    @BatchSize(size = 100)
    private List<AutomationPublicReply> publicReplies = new ArrayList<>();

    @OneToOne(
            mappedBy = "automationRule",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.LAZY
    )
    private AutomationDmCard dmCard;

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

    @Builder.Default
    @Column(
            name = "follow_gate_enabled",
            nullable = false
    )
    private boolean followGateEnabled = false;

    @Column(
            name = "follow_gate_message",
            length = 640
    )
    private String followGateMessage;

    @Column(
            name = "follow_gate_follow_button_title",
            length = 20
    )
    private String followGateFollowButtonTitle;

    @Column(
            name = "follow_gate_done_button_title",
            length = 20
    )
    private String followGateDoneButtonTitle;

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

    public void replaceKeywords(List<AutomationKeyword> newKeywords) {
        if (this.keywords == null) {
            this.keywords = new ArrayList<>();
        }
        this.keywords.clear();
        if (newKeywords == null) {
            return;
        }
        for (AutomationKeyword keywordEntry : newKeywords) {
            keywordEntry.setAutomationRule(this);
            this.keywords.add(keywordEntry);
        }
    }

    public void replaceReplyVariants(List<AutomationReplyVariant> newVariants) {
        if (this.replyVariants == null) {
            this.replyVariants = new ArrayList<>();
        }
        this.replyVariants.clear();
        if (newVariants == null) {
            return;
        }
        for (AutomationReplyVariant variant : newVariants) {
            variant.setAutomationRule(this);
            this.replyVariants.add(variant);
        }
    }

    public void replaceDmCard(AutomationDmCard newDmCard) {
        if (this.dmCard != null && this.dmCard != newDmCard) {
            this.dmCard.setAutomationRule(null);
        }
        this.dmCard = newDmCard;
        if (newDmCard != null) {
            newDmCard.setAutomationRule(this);
        }
    }

    public void replaceTargetMedia(List<AutomationRuleMedia> newTargetMedia) {
        if (this.targetMedia == null) {
            this.targetMedia = new ArrayList<>();
        }
        this.targetMedia.clear();
        if (newTargetMedia == null) {
            return;
        }
        for (AutomationRuleMedia entry : newTargetMedia) {
            entry.setAutomationRule(this);
            this.targetMedia.add(entry);
        }
    }

    public void replacePublicReplies(List<AutomationPublicReply> newPublicReplies) {
        if (this.publicReplies == null) {
            this.publicReplies = new ArrayList<>();
        }
        this.publicReplies.clear();
        if (newPublicReplies == null) {
            return;
        }
        for (AutomationPublicReply reply : newPublicReplies) {
            reply.setAutomationRule(this);
            this.publicReplies.add(reply);
        }
    }

    public List<String> resolvedMediaIds() {
        if (this.targetMedia != null && !this.targetMedia.isEmpty()) {
            return this.targetMedia.stream()
                    .map(AutomationRuleMedia::getMediaId)
                    .filter(id -> id != null && !id.isBlank())
                    .distinct()
                    .toList();
        }
        if (this.mediaId != null && !this.mediaId.isBlank()) {
            return List.of(this.mediaId);
        }
        return List.of();
    }

    public boolean matchesMediaId(String incomingMediaId) {
        List<String> scopedMediaIds = resolvedMediaIds();
        if (scopedMediaIds.isEmpty()) {
            return true;
        }
        return incomingMediaId != null && scopedMediaIds.contains(incomingMediaId);
    }
}
