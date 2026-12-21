package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.SelectedAutomationRule;
import com.autodm.entity.AutomationDmCard;
import com.autodm.entity.AutomationPublicReply;
import com.autodm.entity.AutomationReplyVariant;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.DmCardButton;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.InstagramWebhookEvent;

import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.WebhookEventStatus;

import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class AutomationRuleSelectionService {

    private final AutomationRuleRepository ruleRepository;

    private final InstagramWebhookEventRepository eventRepository;

    private final KeywordMatchingService matchingService;

    private final AutomationRuleCache ruleCache;

    private final EntitlementService entitlementService;

    private final InstagramAccountRepository accountRepository;

    public AutomationRuleSelectionService(
            AutomationRuleRepository ruleRepository,
            InstagramWebhookEventRepository eventRepository,
            KeywordMatchingService matchingService
    ) {
        this(ruleRepository, eventRepository, matchingService, new AutomationRuleCache(0), null, null);
    }

    public AutomationRuleSelectionService(
            AutomationRuleRepository ruleRepository,
            InstagramWebhookEventRepository eventRepository,
            KeywordMatchingService matchingService,
            AutomationRuleCache ruleCache
    ) {
        this(ruleRepository, eventRepository, matchingService, ruleCache, null, null);
    }

    @Autowired
    public AutomationRuleSelectionService(
            AutomationRuleRepository ruleRepository,
            InstagramWebhookEventRepository eventRepository,
            KeywordMatchingService matchingService,
            AutomationRuleCache ruleCache,
            EntitlementService entitlementService,
            InstagramAccountRepository accountRepository
    ) {
        this.ruleRepository = ruleRepository;
        this.eventRepository = eventRepository;
        this.matchingService = matchingService;
        this.ruleCache = ruleCache;
        this.entitlementService = entitlementService;
        this.accountRepository = accountRepository;
    }


    @Transactional(readOnly = true)
    public Optional<SelectedAutomationRule> selectRule(
            Long eventId
    ) {


        if (eventId == null || eventId <= 0) {

            throw new IllegalArgumentException(
                    "Invalid webhook event ID"
            );
        }


        InstagramWebhookEvent event =
                eventRepository.findById(eventId)

                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Webhook event not found"
                                )
                        );


        if (event.getStatus() != WebhookEventStatus.PENDING) {

            return Optional.empty();
        }


        if (event.getCommentText() == null
                || event.getCommentText().isBlank()) {

            return Optional.empty();
        }


        Long accountId =
                event.getInstagramAccount().getId();

        Long userId =
                event.getUser().getId();


        if (!userId.equals(
                event.getInstagramAccount()
                        .getUser()
                        .getId()
        )) {

            return Optional.empty();
        }


        if (!event.getInstagramAccount()
                .getIgUserId()
                .equals(event.getIgAccountId())) {

            return Optional.empty();
        }


        if (!isAccountEligibleForCurrentPlan(userId, accountId)) {
            return Optional.empty();
        }

        if (entitlementService != null && !isFeatureEnabled(userId, PlanFeatureKey.KEYWORD_MATCHING)) {
            return Optional.empty();
        }

        java.util.Set<Long> eligibleRuleIds = resolveEligibleRuleIdsForCurrentPlan(userId);
        if (eligibleRuleIds != null && eligibleRuleIds.isEmpty()) {
            return Optional.empty();
        }

        boolean allowMediaTargeting = isFeatureEnabled(userId, PlanFeatureKey.MEDIA_TARGETING);

        List<AutomationRule> accountRules = ruleCache.getOrLoad(
                accountId,
                () -> ruleRepository.findActiveRulesForAccount(accountId, userId)
        );

        // Existing unrestricted comment rules must never opt owners into replying to DMs.
        boolean story = StoryReply.isStory(event.getCommentId());
        var eligibleRules = accountRules.stream()
                .filter(rule -> !story || usesMediaTargeting(rule))
                .filter(rule -> eligibleRuleIds == null || eligibleRuleIds.contains(rule.getId()))
                .filter(rule -> allowMediaTargeting || !usesMediaTargeting(rule))
                .filter(rule -> rule.matchesMediaId(event.getMediaId()))
                .filter(rule ->
                        rule.getCreatedAt() != null
                                && event.getCreatedAt() != null
                                && rule.getCreatedAt().isBefore(event.getCreatedAt())
                )
                .filter(this::hasSelectableReply)
                .toList();


        return matchingService
                .findMatchingRule(
                        eligibleRules,
                        event.getCommentText()
                )
                .flatMap(rule -> buildSelectedRule(rule, event, userId, accountId));


    }

    private Optional<SelectedAutomationRule> buildSelectedRule(
            AutomationRule rule,
            InstagramWebhookEvent event,
            Long userId,
            Long accountId
    ) {
        Optional<AutomationPublicReply> publicReply = selectPublicReply(rule, event.getId());
        Long publicReplyId = publicReply.map(AutomationPublicReply::getId).orElse(null);
        String publicReplyMessage = publicReply.map(AutomationPublicReply::getReplyMessage).orElse(null);
        String igUsername = event.getInstagramAccount() != null
                ? event.getInstagramAccount().getUsername()
                : null;

        AutomationDmCard dmCard = rule.getDmCard();
        if (isSelectableDmCard(dmCard)) {
            DmCardPayload cardPayload = toDmCardPayload(dmCard);
            return Optional.of(new SelectedAutomationRule(
                    rule.getId(),
                    null,
                    dmCard.getId(),
                    cardPayload,
                    userId,
                    accountId,
                    event.getIgAccountId(),
                    event.getCommentId(),
                    event.getMediaId(),
                    event.getCommenterId(),
                    cardPayload.title(),
                    publicReplyId,
                    publicReplyMessage,
                    rule.isFollowGateEnabled(),
                    rule.getFollowGateMessage(),
                    rule.getFollowGateFollowButtonTitle(),
                    rule.getFollowGateDoneButtonTitle(),
                    igUsername,
                    rule.getName(),
                    event.getCommenterUsername(),
                    event.getCommentText()
            ));
        }

        return selectReplyVariant(rule, event.getId())
                .map(variant -> new SelectedAutomationRule(
                        rule.getId(),
                        variant.getId(),
                        null,
                        null,
                        userId,
                        accountId,
                        event.getIgAccountId(),
                        event.getCommentId(),
                        event.getMediaId(),
                        event.getCommenterId(),
                        variant.getReplyMessage(),
                        publicReplyId,
                        publicReplyMessage,
                        rule.isFollowGateEnabled(),
                        rule.getFollowGateMessage(),
                        rule.getFollowGateFollowButtonTitle(),
                        rule.getFollowGateDoneButtonTitle(),
                        igUsername,
                        rule.getName(),
                        event.getCommenterUsername(),
                        event.getCommentText()
                ));
    }

    private boolean hasSelectableReply(AutomationRule rule) {
        return rule != null && (isSelectableDmCard(rule.getDmCard()) || hasSelectableReplyVariant(rule));
    }

    private static boolean isSelectableDmCard(AutomationDmCard card) {
        return card != null
                && card.isActive()
                && card.getTitle() != null
                && !card.getTitle().isBlank();
    }

    private static DmCardPayload toDmCardPayload(AutomationDmCard card) {
        List<DmCardPayload.Button> buttons = card.getButtons() == null
                ? List.of()
                : card.getButtons().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator
                        .comparingInt(DmCardButton::getPosition)
                        .thenComparing(
                                DmCardButton::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())
                        ))
                .map(btn -> new DmCardPayload.Button(
                        btn.getButtonType(),
                        btn.getTitle(),
                        btn.getUrl(),
                        btn.getPayload()
                ))
                .toList();

        return new DmCardPayload(
                card.getTemplateType(),
                card.getTitle(),
                card.getSubtitle(),
                card.getImageUrl(),
                card.getDefaultActionUrl(),
                buttons
        );
    }

    private boolean hasSelectableReplyVariant(AutomationRule rule) {
        if (rule == null || rule.getReplyVariants() == null) {
            return false;
        }
        return rule.getReplyVariants().stream()
                .anyMatch(AutomationRuleSelectionService::isSelectableVariant);
    }

    Optional<AutomationReplyVariant> selectReplyVariant(AutomationRule rule, Long eventId) {
        if (rule == null || rule.getReplyVariants() == null) {
            return Optional.empty();
        }

        List<AutomationReplyVariant> activeVariants = rule.getReplyVariants().stream()
                .filter(AutomationRuleSelectionService::isSelectableVariant)
                .sorted(Comparator
                        .comparingInt(AutomationReplyVariant::getPosition)
                        .thenComparing(
                                AutomationReplyVariant::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())
                        ))
                .toList();

        if (activeVariants.isEmpty()) {
            return Optional.empty();
        }
        Long ownerUserId = rule.getInstagramAccount() != null && rule.getInstagramAccount().getUser() != null
                ? rule.getInstagramAccount().getUser().getId()
                : null;
        if (activeVariants.size() == 1
                || (ownerUserId != null && !isFeatureEnabled(ownerUserId, PlanFeatureKey.REPLY_VARIANTS))) {
            return Optional.of(activeVariants.get(0));
        }

        long totalWeight = 0L;
        for (AutomationReplyVariant variant : activeVariants) {
            totalWeight += variant.getWeight();
        }
        if (totalWeight <= 0L) {
            return Optional.of(activeVariants.get(0));
        }

        long eventSeed = eventId != null ? eventId : 0L;
        long ruleSeed = rule.getId() != null ? rule.getId() : 0L;
        long target = Long.remainderUnsigned(
                mix64(eventSeed ^ (ruleSeed * 0x9E3779B97F4A7C15L)),
                totalWeight
        );

        long cumulative = 0L;
        for (AutomationReplyVariant variant : activeVariants) {
            cumulative += variant.getWeight();
            if (target < cumulative) {
                return Optional.of(variant);
            }
        }
        return Optional.of(activeVariants.get(activeVariants.size() - 1));
    }

    Optional<AutomationPublicReply> selectPublicReply(AutomationRule rule, Long eventId) {
        if (rule == null || rule.getPublicReplies() == null) {
            return Optional.empty();
        }

        List<AutomationPublicReply> activeReplies = rule.getPublicReplies().stream()
                .filter(AutomationRuleSelectionService::isSelectablePublicReply)
                .sorted(Comparator
                        .comparingInt(AutomationPublicReply::getPosition)
                        .thenComparing(
                                AutomationPublicReply::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())
                        ))
                .toList();

        if (activeReplies.isEmpty()) {
            return Optional.empty();
        }
        if (activeReplies.size() == 1) {
            return Optional.of(activeReplies.get(0));
        }

        long eventSeed = eventId != null ? eventId : 0L;
        long ruleSeed = rule.getId() != null ? rule.getId() : 0L;
        int index = (int) Long.remainderUnsigned(
                mix64(eventSeed ^ (ruleSeed * 0xBF58476D1CE4E5B9L)),
                activeReplies.size()
        );
        return Optional.of(activeReplies.get(index));
    }

    private static boolean isSelectablePublicReply(AutomationPublicReply reply) {
        return reply != null
                && reply.isActive()
                && reply.getReplyMessage() != null
                && !reply.getReplyMessage().isBlank();
    }

    private static boolean isSelectableVariant(AutomationReplyVariant variant) {
        return variant != null
                && variant.isActive()
                && variant.getWeight() > 0
                && variant.getReplyMessage() != null
                && !variant.getReplyMessage().isBlank();
    }

    private boolean isAccountEligibleForCurrentPlan(Long userId, Long accountId) {
        if (entitlementService == null || accountRepository == null) {
            return true;
        }
        EntitlementResult<Long> limitResult =
                entitlementService.getNumericLimit(userId, PlanFeatureKey.INSTAGRAM_ACCOUNTS.key());
        if (limitResult.status() == EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION) {
            return false;
        }
        long limit = limitResult.status() == EntitlementResult.Status.AVAILABLE
                ? limitResult.value().orElse(0L)
                : 1L;
        if (limit <= 0L) {
            return false;
        }
        List<InstagramAccount> ordered = accountRepository.findAllByUserIdOrderByIdAsc(userId);
        int cap = (int) Math.min(limit, ordered.size());
        for (int i = 0; i < cap; i++) {
            if (Objects.equals(ordered.get(i).getId(), accountId)) {
                return true;
            }
        }
        return false;
    }

    private java.util.Set<Long> resolveEligibleRuleIdsForCurrentPlan(Long userId) {
        if (entitlementService == null) {
            return null;
        }
        EntitlementResult<Long> limitResult =
                entitlementService.getNumericLimit(userId, PlanFeatureKey.AUTOMATION_RULES.key());
        if (limitResult.status() != EntitlementResult.Status.AVAILABLE) {
            return java.util.Set.of();
        }
        long limit = limitResult.value().orElse(0L);
        if (limit <= 0L) {
            return java.util.Set.of();
        }
        List<Long> orderedRuleIds = ruleRepository.findActiveRuleIdsByUserIdOrdered(userId);
        int cap = (int) Math.min(limit, orderedRuleIds.size());
        return new java.util.HashSet<>(orderedRuleIds.subList(0, cap));
    }

    private boolean isFeatureEnabled(Long userId, PlanFeatureKey featureKey) {
        if (entitlementService == null || userId == null) {
            return true;
        }
        EntitlementResult<Boolean> result = entitlementService.hasFeature(userId, featureKey.key());
        return result.status() == EntitlementResult.Status.AVAILABLE
                && Boolean.TRUE.equals(result.value().orElse(false));
    }

    private static boolean usesMediaTargeting(AutomationRule rule) {
        if (rule == null) {
            return false;
        }
        boolean hasLegacyMedia = rule.getMediaId() != null && !rule.getMediaId().isBlank();
        boolean hasTargetMedia = rule.getTargetMedia() != null && !rule.getTargetMedia().isEmpty();
        return hasLegacyMedia || hasTargetMedia;
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
