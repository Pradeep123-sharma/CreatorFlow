package com.autodm.service;

import com.autodm.dto.AutomationRuleResponse;
import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.dto.UpdateAutomationRuleRequest;

import com.autodm.entity.AutomationRule;
import com.autodm.entity.InstagramAccount;

import com.autodm.enums.MatchType;

import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;

import jakarta.persistence.EntityManager;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AutomationRuleService {

    private final AutomationRuleRepository ruleRepository;

    private final InstagramAccountRepository accountRepository;

    private final UserRepository userRepository;

    private final EntityManager entityManager;

    private final AutomationRuleCache ruleCache;

    @Autowired
    public AutomationRuleService(
            AutomationRuleRepository ruleRepository,
            InstagramAccountRepository accountRepository,
            UserRepository userRepository,
            EntityManager entityManager,
            AutomationRuleCache ruleCache
    ) {
        this.ruleRepository = ruleRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.entityManager = entityManager;
        this.ruleCache = ruleCache;
    }

    private static final int DEFAULT_PRIORITY = 100;

    private static final int MAX_REPLY_LENGTH = 1000;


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

        AutomationRule rule = AutomationRule.builder()

                .instagramAccount(account)

                .name(validateRequiredText(
                        request.name(), "Name", 150
                ))

                .keyword(validateRequiredText(
                        request.keyword(), "Keyword", 255
                ))

                .matchType(
                        request.matchType() == null
                                ? MatchType.EXACT
                                : request.matchType()
                )

                .mediaId(validateMediaId(
                        request.mediaId()
                ))

                .replyMessage(validateRequiredText(
                        request.replyMessage(),
                        "Reply message",
                        MAX_REPLY_LENGTH
                ))

                .active(
                        request.active() == null
                                || request.active()
                )

                .priority(validatePriority(
                        request.priority() == null
                                ? DEFAULT_PRIORITY
                                : request.priority()
                ))

                .build();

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

        if (request.matchType() == null) {
            throw new IllegalArgumentException(
                    "Match type is required"
            );
        }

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

        rule.setName(validateRequiredText(
                request.name(), "Name", 150
        ));

        rule.setKeyword(validateRequiredText(
                request.keyword(), "Keyword", 255
        ));

        rule.setMatchType(request.matchType());

        rule.setMediaId(validateMediaId(
                request.mediaId()
        ));

        rule.setReplyMessage(validateRequiredText(
                request.replyMessage(),
                "Reply message",
                MAX_REPLY_LENGTH
        ));

        rule.setActive(request.active());

        rule.setPriority(validatePriority(
                request.priority()
        ));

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


    private AutomationRuleResponse toResponse(
            AutomationRule rule
    ) {

        return new AutomationRuleResponse(

                rule.getId(),

                rule.getInstagramAccount().getId(),

                rule.getInstagramAccount().getUsername(),

                rule.getName(),

                rule.getKeyword(),

                rule.getMatchType(),

                rule.getMediaId(),

                rule.getReplyMessage(),

                rule.isActive(),

                rule.getPriority(),

                rule.getCreatedAt(),

                rule.getUpdatedAt()
        );
    }
}
