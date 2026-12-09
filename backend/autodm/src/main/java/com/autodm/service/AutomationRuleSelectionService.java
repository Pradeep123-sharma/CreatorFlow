package com.autodm.service;

import com.autodm.dto.SelectedAutomationRule;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.InstagramWebhookEvent;

import com.autodm.enums.WebhookEventStatus;

import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramWebhookEventRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class AutomationRuleSelectionService {

    private final AutomationRuleRepository ruleRepository;

    private final InstagramWebhookEventRepository eventRepository;

    private final KeywordMatchingService matchingService;

    private final AutomationRuleCache ruleCache;

    public AutomationRuleSelectionService(
            AutomationRuleRepository ruleRepository,
            InstagramWebhookEventRepository eventRepository,
            KeywordMatchingService matchingService
    ) {
        this(ruleRepository, eventRepository, matchingService, new AutomationRuleCache(0));
    }

    @Autowired
    public AutomationRuleSelectionService(
            AutomationRuleRepository ruleRepository,
            InstagramWebhookEventRepository eventRepository,
            KeywordMatchingService matchingService,
            AutomationRuleCache ruleCache
    ) {
        this.ruleRepository = ruleRepository;
        this.eventRepository = eventRepository;
        this.matchingService = matchingService;
        this.ruleCache = ruleCache;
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


        List<AutomationRule> accountRules = ruleCache.getOrLoad(
                accountId,
                () -> ruleRepository.findActiveRulesForAccount(accountId, userId)
        );

        var eligibleRules = accountRules.stream()
                .filter(rule ->
                        rule.getMediaId() == null
                                || rule.getMediaId().equals(event.getMediaId())
                )
                .filter(rule ->
                        rule.getCreatedAt() != null
                                && event.getCreatedAt() != null
                                && rule.getCreatedAt().isBefore(event.getCreatedAt())
                )
                .toList();


        return matchingService
                .findMatchingRule(
                        eligibleRules,
                        event.getCommentText()
                )
                .map(rule -> new SelectedAutomationRule(
                        rule.getId(),
                        userId,
                        accountId,
                        event.getIgAccountId(),
                        event.getCommentId(),
                        event.getMediaId(),
                        event.getCommenterId(),
                        rule.getReplyMessage()
                ));


    }
}
