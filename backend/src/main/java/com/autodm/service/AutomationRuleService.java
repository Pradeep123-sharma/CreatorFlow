package com.autodm.service;

import com.autodm.dto.AutomationKeywordRequest;
import com.autodm.dto.AutomationKeywordResponse;
import com.autodm.dto.AutomationPublicReplyRequest;
import com.autodm.dto.AutomationPublicReplyResponse;
import com.autodm.dto.AutomationReplyVariantRequest;
import com.autodm.dto.AutomationReplyVariantResponse;
import com.autodm.dto.AutomationRuleResponse;
import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.dto.DmCardButtonRequest;
import com.autodm.dto.DmCardButtonResponse;
import com.autodm.dto.DmCardPayload;
import com.autodm.dto.DmCardRequest;
import com.autodm.dto.DmCardResponse;
import com.autodm.dto.UpdateAutomationRuleRequest;

import com.autodm.entity.AutomationDmCard;
import com.autodm.entity.AutomationKeyword;
import com.autodm.entity.AutomationPublicReply;
import com.autodm.entity.AutomationReplyVariant;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.AutomationRuleMedia;
import com.autodm.entity.DmCardButton;
import com.autodm.entity.InstagramAccount;

import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.MatchType;
import com.autodm.enums.PlanFeatureKey;

import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;

import jakarta.persistence.EntityManager;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class AutomationRuleService {

    private final AutomationRuleRepository ruleRepository;

    private final InstagramAccountRepository accountRepository;

    private final UserRepository userRepository;

    private final EntityManager entityManager;

    private final AutomationRuleCache ruleCache;

    private final EntitlementService entitlementService;

    public AutomationRuleService(
            AutomationRuleRepository ruleRepository,
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EntityManager entityManager,
            AutomationRuleCache ruleCache
    ) {
        this(ruleRepository, accountRepository, userRepository, entityManager, ruleCache, null);
    }

    @Autowired
    public AutomationRuleService(
            AutomationRuleRepository ruleRepository,
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EntityManager entityManager,
            AutomationRuleCache ruleCache,
            EntitlementService entitlementService
    ) {
        this.ruleRepository = ruleRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.entityManager = entityManager;
        this.ruleCache = ruleCache;
        this.entitlementService = entitlementService;
    }

    private static final int DEFAULT_PRIORITY = 100;

    private static final int MAX_REPLY_LENGTH = 1000;

    private static final int MAX_KEYWORDS_PER_RULE = 20;

    private static final int MAX_REPLY_VARIANTS_PER_RULE = 20;

    private static final int MAX_PUBLIC_REPLIES_PER_RULE = 5;

    private static final int MAX_MEDIA_IDS_PER_RULE = 50;


    @Transactional
    public AutomationRuleResponse createRule(
            String email,
            CreateAutomationRuleRequest request
    ) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Request is required"
            );
        }

        Long userId = getUserId(email);

        InstagramAccount account = getOwnedAccount(
                userId,
                request.instagramAccountId()
        );

        boolean active = request.active() == null || request.active();

        List<AutomationKeyword> resolvedKeywords = resolveKeywords(
                request.keywords(),
                request.keyword(),
                request.matchType(),
                false
        );

        AutomationDmCard resolvedDmCard = resolveDmCard(request.dmCard());
        boolean hasActiveDmCard = resolvedDmCard != null && resolvedDmCard.isActive();

        List<AutomationReplyVariant> resolvedVariants = resolveReplyVariants(
                request.replyVariants(),
                request.replyMessage(),
                active,
                hasActiveDmCard
        );

        List<AutomationRuleMedia> resolvedTargetMedia = resolveTargetMedia(
                request.mediaIds(),
                request.mediaId()
        );

        List<AutomationPublicReply> resolvedPublicReplies = resolvePublicReplies(
                request.publicReplies()
        );

        boolean followGateEnabled = Boolean.TRUE.equals(request.followGateEnabled());

        enforceRuleCreateEntitlements(
                userId,
                resolvedKeywords,
                resolvedTargetMedia,
                followGateEnabled,
                resolvedVariants,
                resolvedPublicReplies,
                hasActiveDmCard
        );
        String followGateMessage = validateOptionalText(
                request.followGateMessage(),
                "Follow gate message",
                640
        );
        String followGateFollowButtonTitle = validateOptionalText(
                request.followGateFollowButtonTitle(),
                "Follow gate follow button label",
                20
        );
        String followGateDoneButtonTitle = validateOptionalText(
                request.followGateDoneButtonTitle(),
                "Follow gate confirm button label",
                20
        );

        AutomationRule rule = AutomationRule.builder()

                .instagramAccount(account)

                .name(validateRequiredText(
                        request.name(), "Name", 150
                ))

                .mediaId(resolvedTargetMedia.size() == 1
                        ? resolvedTargetMedia.get(0).getMediaId()
                        : null)

                .active(active)

                .priority(validatePriority(
                        request.priority() == null
                                ? DEFAULT_PRIORITY
                                : request.priority()
                ))

                .followGateEnabled(followGateEnabled)

                .followGateMessage(followGateMessage)

                .followGateFollowButtonTitle(followGateFollowButtonTitle)

                .followGateDoneButtonTitle(followGateDoneButtonTitle)

                .build();

        rule.replaceKeywords(resolvedKeywords);
        rule.replaceReplyVariants(resolvedVariants);
        rule.replacePublicReplies(resolvedPublicReplies);
        rule.replaceDmCard(resolvedDmCard);
        rule.replaceTargetMedia(resolvedTargetMedia);

        return saveAndMap(rule);
    }


    @Transactional(readOnly = true)
    public List<AutomationRuleResponse> getRules(
            String email
    ) {

        Long userId = getUserId(email);

        return ruleRepository
                .findAllByInstagramAccount_User_IdOrderByPriorityAscIdAsc(
                        userId
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }


    @Transactional(readOnly = true)
    public List<AutomationRuleResponse> getAccountRules(
            String email,
            Long instagramAccountId
    ) {

        Long userId = getUserId(email);

        getOwnedAccount(
                userId,
                instagramAccountId
        );

        return ruleRepository
                .findAllByInstagramAccount_IdAndInstagramAccount_User_IdOrderByPriorityAscIdAsc(
                        instagramAccountId,
                        userId
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }


    @Transactional(readOnly = true)
    public AutomationRuleResponse getRule(
            String email,
            Long ruleId
    ) {

        Long userId = getUserId(email);

        AutomationRule rule = getOwnedRule(
                userId,
                ruleId
        );

        return toResponse(rule);
    }


    @Transactional
    public AutomationRuleResponse updateRule(
            String email,
            Long ruleId,
            UpdateAutomationRuleRequest request
    ) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Request is required"
            );
        }

        Long userId = getUserId(email);

        AutomationRule rule = getOwnedRule(
                userId,
                ruleId
        );

        if (request.active() == null) {
            throw new IllegalArgumentException(
                    "Active status is required"
            );
        }

        if (request.priority() == null) {
            throw new IllegalArgumentException(
                    "Priority is required"
            );
        }

        String name = validateRequiredText(
                request.name(), "Name", 150
        );
        List<AutomationKeyword> resolvedKeywords = resolveKeywords(
                request.keywords(),
                request.keyword(),
                request.matchType(),
                true
        );
        List<AutomationRuleMedia> resolvedTargetMedia = resolveTargetMedia(
                request.mediaIds(),
                request.mediaId()
        );
        AutomationDmCard resolvedDmCard = resolveDmCard(request.dmCard());
        boolean hasActiveDmCard = resolvedDmCard != null && resolvedDmCard.isActive();
        List<AutomationReplyVariant> resolvedVariants = resolveReplyVariants(
                request.replyVariants(),
                request.replyMessage(),
                request.active(),
                hasActiveDmCard
        );
        List<AutomationPublicReply> resolvedPublicReplies = resolvePublicReplies(
                request.publicReplies()
        );
        int priority = validatePriority(
                request.priority()
        );
        boolean followGateProvided = request.followGateEnabled() != null;
        boolean followGateEnabled = followGateProvided
                ? request.followGateEnabled()
                : rule.isFollowGateEnabled();

        enforceRuleUpdateEntitlements(
                userId,
                rule,
                request.active(),
                resolvedKeywords,
                resolvedTargetMedia,
                followGateEnabled,
                resolvedVariants,
                resolvedPublicReplies,
                hasActiveDmCard
        );
        String followGateMessage = followGateProvided
                ? (followGateEnabled
                        ? validateOptionalText(request.followGateMessage(), "Follow gate message", 640)
                        : null)
                : (request.followGateMessage() != null
                        ? validateOptionalText(request.followGateMessage(), "Follow gate message", 640)
                        : rule.getFollowGateMessage());
        String followGateFollowButtonTitle = followGateProvided
                ? (followGateEnabled
                        ? validateOptionalText(request.followGateFollowButtonTitle(), "Follow gate follow button label", 20)
                        : null)
                : (request.followGateFollowButtonTitle() != null
                        ? validateOptionalText(request.followGateFollowButtonTitle(), "Follow gate follow button label", 20)
                        : rule.getFollowGateFollowButtonTitle());
        String followGateDoneButtonTitle = followGateProvided
                ? (followGateEnabled
                        ? validateOptionalText(request.followGateDoneButtonTitle(), "Follow gate confirm button label", 20)
                        : null)
                : (request.followGateDoneButtonTitle() != null
                        ? validateOptionalText(request.followGateDoneButtonTitle(), "Follow gate confirm button label", 20)
                        : rule.getFollowGateDoneButtonTitle());

        rule.setName(name);
        rule.setMediaId(resolvedTargetMedia.size() == 1
                ? resolvedTargetMedia.get(0).getMediaId()
                : null);
        rule.setActive(request.active());
        rule.setPriority(priority);
        rule.setFollowGateEnabled(followGateEnabled);
        rule.setFollowGateMessage(followGateMessage);
        rule.setFollowGateFollowButtonTitle(followGateFollowButtonTitle);
        rule.setFollowGateDoneButtonTitle(followGateDoneButtonTitle);

        if (!rule.getKeywords().isEmpty()) {
            rule.getKeywords().clear();
            entityManager.flush();
        }
        rule.replaceKeywords(resolvedKeywords);

        if (!rule.getReplyVariants().isEmpty()) {
            rule.getReplyVariants().clear();
            entityManager.flush();
        }
        rule.replaceReplyVariants(resolvedVariants);

        if (!rule.getPublicReplies().isEmpty()) {
            rule.getPublicReplies().clear();
            entityManager.flush();
        }
        rule.replacePublicReplies(resolvedPublicReplies);

        if (!rule.getTargetMedia().isEmpty()) {
            rule.getTargetMedia().clear();
            entityManager.flush();
        }
        rule.replaceTargetMedia(resolvedTargetMedia);

        applyDmCardUpdate(rule, resolvedDmCard);

        return saveAndMap(rule);
    }


    @Transactional
    public AutomationRuleResponse setRuleActive(
            String email,
            Long ruleId,
            boolean active
    ) {

        Long userId = getUserId(email);

        AutomationRule rule = getOwnedRule(
                userId,
                ruleId
        );

        boolean hasActiveVariant = rule.getReplyVariants() != null
                && rule.getReplyVariants().stream().anyMatch(AutomationReplyVariant::isActive);
        boolean hasActiveDmCard = rule.getDmCard() != null && rule.getDmCard().isActive();

        if (active && !hasActiveVariant && !hasActiveDmCard) {
            throw new IllegalArgumentException(
                    "At least one active reply variant is required when rule is active"
            );
        }

        if (active && !rule.isActive()) {
            enforceActiveRuleLimit(userId);
        }

        rule.setActive(active);

        return saveAndMap(rule);
    }


    @Transactional
    public void deleteRule(
            String email,
            Long ruleId
    ) {

        Long userId = getUserId(email);

        AutomationRule rule = getOwnedRule(
                userId,
                ruleId
        );

        Long accountId = rule.getInstagramAccount().getId();
        ruleRepository.delete(rule);
        ruleCache.evict(accountId);
    }


    private Long getUserId(String email) {

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "Authenticated user is required"
            );
        }

        return userRepository.findByEmail(email)

                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "User not found"
                        )
                )

                .getId();
    }


    private InstagramAccount getOwnedAccount(
            Long userId,
            Long accountId
    ) {

        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException(
                    "Invalid Instagram account ID"
            );
        }

        return accountRepository.findById(accountId)

                .filter(account ->
                        userId.equals(
                                account.getUser().getId()
                        )
                )

                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Instagram account not found"
                        )
                );
    }


    private AutomationRule getOwnedRule(
            Long userId,
            Long ruleId
    ) {

        if (ruleId == null || ruleId <= 0) {
            throw new IllegalArgumentException(
                    "Invalid automation rule ID"
            );
        }

        return ruleRepository
                .findByIdAndInstagramAccount_User_Id(
                        ruleId,
                        userId
                )

                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Automation rule not found"
                        )
                );
    }


    private String validateRequiredText(
            String value,
            String fieldName,
            int maxLength
    ) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    fieldName + " is required"
            );
        }

        String normalized = value.strip();

        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName
                            + " must not exceed "
                            + maxLength
                            + " characters"
            );
        }

        return normalized;
    }


    private List<AutomationRuleMedia> resolveTargetMedia(
            List<String> mediaIds,
            String legacyMediaId
    ) {
        Set<String> uniqueMediaIds = new LinkedHashSet<>();

        if (mediaIds != null) {
            if (mediaIds.size() > MAX_MEDIA_IDS_PER_RULE) {
                throw new IllegalArgumentException(
                        "Media IDs must not exceed " + MAX_MEDIA_IDS_PER_RULE
                );
            }
            for (String item : mediaIds) {
                if (item == null || item.isBlank()) {
                    throw new IllegalArgumentException("Invalid Instagram media ID");
                }
                uniqueMediaIds.add(validateMediaId(item));
            }
        }

        if (uniqueMediaIds.isEmpty()) {
            String singleMediaId = validateMediaId(legacyMediaId);
            if (singleMediaId != null) {
                uniqueMediaIds.add(singleMediaId);
            }
        }

        if (uniqueMediaIds.size() > MAX_MEDIA_IDS_PER_RULE) {
            throw new IllegalArgumentException(
                    "Media IDs must not exceed " + MAX_MEDIA_IDS_PER_RULE
            );
        }

        return uniqueMediaIds.stream()
                .map(id -> AutomationRuleMedia.builder().mediaId(id).build())
                .toList();
    }

    private String validateMediaId(String mediaId) {

        if (mediaId == null || mediaId.isBlank()) {
            return null;
        }

        String normalized = mediaId.strip();

        if (normalized.length() > 100) {
            throw new IllegalArgumentException(
                    "Media ID must not exceed 100 characters"
            );
        }

        if (!normalized.matches("[0-9]+")) {
            throw new IllegalArgumentException(
                    "Invalid Instagram media ID"
            );
        }

        return normalized;
    }


    private int validatePriority(int priority) {

        if (priority < 0) {
            throw new IllegalArgumentException(
                    "Priority cannot be negative"
            );
        }

        return priority;
    }


    private AutomationRuleResponse saveAndMap(
            AutomationRule rule
    ) {

        AutomationRule savedRule =
                ruleRepository.saveAndFlush(rule);

        entityManager.refresh(savedRule);
        ruleCache.evict(savedRule.getInstagramAccount().getId());

        return toResponse(savedRule);
    }


    private List<AutomationKeyword> resolveKeywords(
            List<AutomationKeywordRequest> keywordRequests,
            String legacyKeyword,
            MatchType legacyMatchType,
            boolean requireMatchType
    ) {
        if (keywordRequests == null) {
            String normalized = validateRequiredText(legacyKeyword, "Keyword", 255);
            MatchType matchType = resolveMatchType(legacyMatchType, requireMatchType);
            return List.of(AutomationKeyword.builder()
                    .keyword(normalized)
                    .matchType(matchType)
                    .build());
        }

        if (keywordRequests.isEmpty()) {
            throw new IllegalArgumentException("At least one keyword is required");
        }
        if (keywordRequests.size() > MAX_KEYWORDS_PER_RULE) {
            throw new IllegalArgumentException(
                    "Keywords must not exceed " + MAX_KEYWORDS_PER_RULE
            );
        }

        List<AutomationKeyword> resolved = new ArrayList<>(keywordRequests.size());
        Set<String> seen = new HashSet<>();

        for (AutomationKeywordRequest item : keywordRequests) {
            if (item == null) {
                throw new IllegalArgumentException("Keyword entry is required");
            }
            String normalized = validateRequiredText(item.keyword(), "Keyword", 255);
            MatchType matchType = resolveMatchType(item.matchType(), requireMatchType);
            String dedupeKey = normalized.toLowerCase(Locale.ROOT) + "|" + matchType.name();
            if (!seen.add(dedupeKey)) {
                throw new IllegalArgumentException("Duplicate keyword is not allowed");
            }
            resolved.add(AutomationKeyword.builder()
                    .keyword(normalized)
                    .matchType(matchType)
                    .build());
        }

        return resolved;
    }

    private MatchType resolveMatchType(MatchType matchType, boolean required) {
        if (matchType == null) {
            if (required) {
                throw new IllegalArgumentException("Match type is required");
            }
            return MatchType.EXACT;
        }
        return matchType;
    }


    private List<AutomationReplyVariant> resolveReplyVariants(
            List<AutomationReplyVariantRequest> variantRequests,
            String legacyReplyMessage,
            boolean ruleActive,
            boolean hasActiveDmCard
    ) {
        if (variantRequests == null) {
            if (hasActiveDmCard && (legacyReplyMessage == null || legacyReplyMessage.isBlank())) {
                return List.of();
            }
            String normalized = validateRequiredText(
                    legacyReplyMessage,
                    "Reply message",
                    MAX_REPLY_LENGTH
            );
            return List.of(AutomationReplyVariant.builder()
                    .replyMessage(normalized)
                    .weight(1)
                    .position(0)
                    .active(true)
                    .build());
        }

        if (variantRequests.isEmpty()) {
            if (hasActiveDmCard) {
                return List.of();
            }
            throw new IllegalArgumentException("At least one reply variant is required");
        }
        if (variantRequests.size() > MAX_REPLY_VARIANTS_PER_RULE) {
            throw new IllegalArgumentException(
                    "Reply variants must not exceed " + MAX_REPLY_VARIANTS_PER_RULE
            );
        }

        List<AutomationReplyVariant> resolved = new ArrayList<>(variantRequests.size());
        boolean hasActive = false;

        for (int i = 0; i < variantRequests.size(); i++) {
            AutomationReplyVariantRequest item = variantRequests.get(i);
            if (item == null) {
                throw new IllegalArgumentException("Reply variant entry is required");
            }

            String message = validateRequiredText(
                    item.replyMessage(),
                    "Reply message",
                    MAX_REPLY_LENGTH
            );
            int weight = item.weight() == null ? 1 : item.weight();
            if (weight <= 0) {
                throw new IllegalArgumentException("Reply variant weight must be positive");
            }
            int position = item.position() == null ? i : item.position();
            if (position < 0) {
                throw new IllegalArgumentException("Reply variant position cannot be negative");
            }
            boolean active = item.active() == null || item.active();
            if (active) {
                hasActive = true;
            }

            resolved.add(AutomationReplyVariant.builder()
                    .replyMessage(message)
                    .weight(weight)
                    .position(position)
                    .active(active)
                    .build());
        }

        if (ruleActive && !hasActive && !hasActiveDmCard) {
            throw new IllegalArgumentException(
                    "At least one active reply variant is required when rule is active"
            );
        }

        return resolved;
    }

    private List<AutomationPublicReply> resolvePublicReplies(
            List<AutomationPublicReplyRequest> publicReplyRequests
    ) {
        if (publicReplyRequests == null || publicReplyRequests.isEmpty()) {
            return List.of();
        }
        if (publicReplyRequests.size() > MAX_PUBLIC_REPLIES_PER_RULE) {
            throw new IllegalArgumentException(
                    "Public replies must not exceed " + MAX_PUBLIC_REPLIES_PER_RULE
            );
        }

        List<AutomationPublicReply> resolved = new ArrayList<>(publicReplyRequests.size());
        for (int i = 0; i < publicReplyRequests.size(); i++) {
            AutomationPublicReplyRequest item = publicReplyRequests.get(i);
            if (item == null) {
                throw new IllegalArgumentException("Public reply entry is required");
            }
            String message = validateRequiredText(
                    item.replyMessage(),
                    "Public reply message",
                    MAX_REPLY_LENGTH
            );
            int position = item.position() == null ? i : item.position();
            if (position < 0) {
                throw new IllegalArgumentException("Public reply position cannot be negative");
            }
            boolean active = item.active() == null || item.active();
            resolved.add(AutomationPublicReply.builder()
                    .replyMessage(message)
                    .position(position)
                    .active(active)
                    .build());
        }
        return resolved;
    }

    private AutomationDmCard resolveDmCard(DmCardRequest request) {
        if (request == null) {
            return null;
        }

        List<DmCardButtonRequest> buttonRequests = request.buttons() == null ? List.of() : request.buttons();
        List<DmCardPayload.Button> validatedButtons = new ArrayList<>(buttonRequests.size());
        List<Integer> positions = new ArrayList<>(buttonRequests.size());

        for (int i = 0; i < buttonRequests.size(); i++) {
            DmCardButtonRequest btnReq = buttonRequests.get(i);
            if (btnReq == null) {
                throw new IllegalArgumentException("DM card button entry is required");
            }
            DmCardButtonType btnType = btnReq.buttonType() == null ? DmCardButtonType.WEB_URL : btnReq.buttonType();
            int position = btnReq.position() == null ? i : btnReq.position();
            if (position < 0) {
                throw new IllegalArgumentException("DM card button position cannot be negative");
            }
            validatedButtons.add(new DmCardPayload.Button(
                    btnType,
                    btnReq.title(),
                    btnReq.url(),
                    btnReq.payload()
            ));
            positions.add(position);
        }

        DmCardPayload payload = new DmCardPayload(
                request.templateType(),
                request.title(),
                request.subtitle(),
                request.imageUrl(),
                request.defaultActionUrl(),
                validatedButtons
        );

        boolean active = request.active() == null || request.active();

        AutomationDmCard card = AutomationDmCard.builder()
                .templateType(payload.templateType())
                .title(payload.title())
                .subtitle(payload.subtitle())
                .imageUrl(payload.imageUrl())
                .defaultActionUrl(payload.defaultActionUrl())
                .active(active)
                .build();

        List<DmCardButton> buttonEntities = new ArrayList<>(validatedButtons.size());
        for (int i = 0; i < validatedButtons.size(); i++) {
            DmCardPayload.Button button = validatedButtons.get(i);
            buttonEntities.add(DmCardButton.builder()
                    .buttonType(button.buttonType())
                    .title(button.title())
                    .url(button.url())
                    .payload(button.payload())
                    .position(positions.get(i))
                    .build());
        }
        card.replaceButtons(buttonEntities);
        return card;
    }

    private void applyDmCardUpdate(AutomationRule rule, AutomationDmCard resolvedDmCard) {
        AutomationDmCard existing = rule.getDmCard();
        if (resolvedDmCard == null) {
            if (existing != null) {
                rule.replaceDmCard(null);
                entityManager.flush();
            }
            return;
        }

        if (existing == null) {
            rule.replaceDmCard(resolvedDmCard);
            return;
        }

        existing.setTemplateType(resolvedDmCard.getTemplateType());
        existing.setTitle(resolvedDmCard.getTitle());
        existing.setSubtitle(resolvedDmCard.getSubtitle());
        existing.setImageUrl(resolvedDmCard.getImageUrl());
        existing.setDefaultActionUrl(resolvedDmCard.getDefaultActionUrl());
        existing.setActive(resolvedDmCard.isActive());

        if (!existing.getButtons().isEmpty()) {
            existing.getButtons().clear();
            entityManager.flush();
        }
        existing.replaceButtons(new ArrayList<>(resolvedDmCard.getButtons()));
    }


    private AutomationRuleResponse toResponse(
            AutomationRule rule
    ) {
        List<AutomationKeywordResponse> keywordResponses = rule.getKeywords() == null
                ? List.of()
                : rule.getKeywords().stream()
                .map(kw -> new AutomationKeywordResponse(
                        kw.getId(),
                        kw.getKeyword(),
                        kw.getMatchType()
                ))
                .toList();

        List<AutomationReplyVariantResponse> variantResponses = rule.getReplyVariants() == null
                ? List.of()
                : rule.getReplyVariants().stream()
                .map(variant -> new AutomationReplyVariantResponse(
                        variant.getId(),
                        variant.getReplyMessage(),
                        variant.getWeight(),
                        variant.getPosition(),
                        variant.isActive()
                ))
                .toList();

        List<AutomationPublicReplyResponse> publicReplyResponses = rule.getPublicReplies() == null
                ? List.of()
                : rule.getPublicReplies().stream()
                .map(reply -> new AutomationPublicReplyResponse(
                        reply.getId(),
                        reply.getReplyMessage(),
                        reply.getPosition(),
                        reply.isActive()
                ))
                .toList();

        DmCardResponse dmCardResponse = toDmCardResponse(rule.getDmCard());

        String primaryKeyword = keywordResponses.isEmpty()
                ? null
                : keywordResponses.get(0).keyword();
        MatchType primaryMatchType = keywordResponses.isEmpty()
                ? null
                : keywordResponses.get(0).matchType();

        String primaryReplyMessage = variantResponses.stream()
                .filter(AutomationReplyVariantResponse::active)
                .findFirst()
                .map(AutomationReplyVariantResponse::replyMessage)
                .orElseGet(() -> {
                    if (!variantResponses.isEmpty()) {
                        return variantResponses.get(0).replyMessage();
                    }
                    return dmCardResponse != null ? dmCardResponse.title() : null;
                });

        List<String> mediaIds = rule.resolvedMediaIds();
        String primaryMediaId = mediaIds.size() == 1 ? mediaIds.get(0) : null;

        return new AutomationRuleResponse(

                rule.getId(),

                rule.getInstagramAccount().getId(),

                rule.getInstagramAccount().getUsername(),

                rule.getName(),

                primaryKeyword,

                primaryMatchType,

                keywordResponses,

                primaryMediaId,

                mediaIds,

                primaryReplyMessage,

                variantResponses,

                publicReplyResponses,

                dmCardResponse,

                rule.isActive(),

                rule.getPriority(),

                rule.isFollowGateEnabled(),

                rule.getFollowGateMessage(),

                rule.getFollowGateFollowButtonTitle(),

                rule.getFollowGateDoneButtonTitle(),

                rule.getCreatedAt(),

                rule.getUpdatedAt()
        );
    }

    private static String validateOptionalText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters");
        }
        return normalized;
    }

    private DmCardResponse toDmCardResponse(AutomationDmCard card) {
        if (card == null) {
            return null;
        }
        List<DmCardButtonResponse> buttonResponses = card.getButtons() == null
                ? List.of()
                : card.getButtons().stream()
                .map(btn -> new DmCardButtonResponse(
                        btn.getId(),
                        btn.getButtonType(),
                        btn.getTitle(),
                        btn.getUrl(),
                        btn.getPayload(),
                        btn.getPosition()
                ))
                .toList();

        return new DmCardResponse(
                card.getId(),
                card.getTemplateType(),
                card.getTitle(),
                card.getSubtitle(),
                card.getImageUrl(),
                card.getDefaultActionUrl(),
                card.isActive(),
                buttonResponses
        );
    }

    private void enforceRuleCreateEntitlements(
            Long userId,
            List<AutomationKeyword> keywords,
            List<AutomationRuleMedia> targetMedia,
            boolean followGateEnabled,
            List<AutomationReplyVariant> variants,
            List<AutomationPublicReply> publicReplies,
            boolean hasActiveDmCard
    ) {
        if (entitlementService == null) {
            return;
        }
        long limit = requireNumericLimit(
                userId,
                PlanFeatureKey.AUTOMATION_RULES,
                "An active subscription plan is required to create automation rules",
                "Your current plan does not allow creating automation rules"
        );
        long totalRules = ruleRepository.countByInstagramAccount_User_Id(userId);
        if (totalRules >= limit) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Automation rule limit reached (" + totalRules + "/" + limit + ") for your current plan"
            );
        }
        enforceFeatureUsage(
                userId,
                keywords,
                targetMedia,
                followGateEnabled,
                variants,
                publicReplies,
                hasActiveDmCard
        );
    }

    private void enforceRuleUpdateEntitlements(
            Long userId,
            AutomationRule existingRule,
            boolean targetActive,
            List<AutomationKeyword> keywords,
            List<AutomationRuleMedia> targetMedia,
            boolean followGateEnabled,
            List<AutomationReplyVariant> variants,
            List<AutomationPublicReply> publicReplies,
            boolean hasActiveDmCard
    ) {
        if (entitlementService == null) {
            return;
        }
        if (targetActive && !existingRule.isActive()) {
            enforceActiveRuleLimit(userId);
        } else {
            requireNumericLimit(
                    userId,
                    PlanFeatureKey.AUTOMATION_RULES,
                    "An active subscription plan is required to update automation rules",
                    "Your current plan does not allow automation rules"
            );
        }
        enforceFeatureUsage(
                userId,
                keywords,
                targetMedia,
                followGateEnabled,
                variants,
                publicReplies,
                hasActiveDmCard
        );
    }

    private void enforceActiveRuleLimit(Long userId) {
        if (entitlementService == null) {
            return;
        }
        long limit = requireNumericLimit(
                userId,
                PlanFeatureKey.AUTOMATION_RULES,
                "An active subscription plan is required to activate automation rules",
                "Your current plan does not allow automation rules"
        );
        long activeRules = ruleRepository.countByInstagramAccount_User_IdAndActiveTrue(userId);
        if (activeRules >= limit) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Active automation rule limit reached (" + activeRules + "/" + limit + ") for your current plan"
            );
        }
    }

    private void enforceFeatureUsage(
            Long userId,
            List<AutomationKeyword> keywords,
            List<AutomationRuleMedia> targetMedia,
            boolean followGateEnabled,
            List<AutomationReplyVariant> variants,
            List<AutomationPublicReply> publicReplies,
            boolean hasActiveDmCard
    ) {
        if (!keywords.isEmpty()) {
            requireFeature(userId, PlanFeatureKey.KEYWORD_MATCHING, "Keyword matching");
        }
        if (!targetMedia.isEmpty()) {
            requireFeature(userId, PlanFeatureKey.MEDIA_TARGETING, "Media targeting");
        }
        if (followGateEnabled) {
            requireFeature(userId, PlanFeatureKey.FOLLOW_GATE, "Follow gate");
        }
        if (variants.size() > 1) {
            requireFeature(userId, PlanFeatureKey.REPLY_VARIANTS, "Multiple reply variants");
        }
        if (!publicReplies.isEmpty()) {
            requireFeature(userId, PlanFeatureKey.PUBLIC_REPLIES, "Public comment replies");
        }
        if (hasActiveDmCard) {
            requireFeature(userId, PlanFeatureKey.DM_CARDS, "DM cards");
        }
    }

    private long requireNumericLimit(
            Long userId,
            PlanFeatureKey featureKey,
            String noSubscriptionMessage,
            String missingEntitlementMessage
    ) {
        EntitlementResult<Long> result = entitlementService.getNumericLimit(userId, featureKey.key());
        if (result.status() == EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, noSubscriptionMessage);
        }
        if (result.status() != EntitlementResult.Status.AVAILABLE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, missingEntitlementMessage);
        }
        return result.value().orElse(0L);
    }

    private void requireFeature(Long userId, PlanFeatureKey featureKey, String featureLabel) {
        EntitlementResult<Boolean> result = entitlementService.hasFeature(userId, featureKey.key());
        if (result.status() == EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "An active subscription plan is required to use " + featureLabel
            );
        }
        if (result.status() != EntitlementResult.Status.AVAILABLE
                || !Boolean.TRUE.equals(result.value().orElse(false))) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    featureLabel + " is not included in your current plan"
            );
        }
    }
}
