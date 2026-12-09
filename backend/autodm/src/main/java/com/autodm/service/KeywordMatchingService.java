
package com.autodm.service;

import com.autodm.entity.AutomationRule;
import com.autodm.enums.MatchType;

import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
public class KeywordMatchingService {

    public boolean matches(
            String commentText,
            String keyword,
            MatchType matchType
    ) {

        if (commentText == null
                || keyword == null
                || matchType == null) {

            return false;
        }

        String normalizedComment = normalize(commentText);

        String normalizedKeyword = normalize(keyword);

        if (normalizedComment.isBlank()
                || normalizedKeyword.isBlank()) {

            return false;
        }

        return switch (matchType) {

            case EXACT ->
                    normalizedComment.equals(
                            normalizedKeyword
                    );

            case CONTAINS ->
                    normalizedComment.contains(
                            normalizedKeyword
                    );
        };
    }

    public Optional<AutomationRule> findMatchingRule(
            List<AutomationRule> eligibleRules,
            String commentText
    ) {

        if (eligibleRules == null
                || eligibleRules.isEmpty()
                || commentText == null
                || commentText.isBlank()) {

            return Optional.empty();
        }

        return eligibleRules.stream()

                .filter(Objects::nonNull)

                .filter(AutomationRule::isActive)

                .filter(rule -> matches(
                        commentText,
                        rule.getKeyword(),
                        rule.getMatchType()
                ))

                .min(
                        Comparator
                                .comparingInt(
                                        AutomationRule::getPriority
                                )
                                .thenComparing(
                                        AutomationRule::getId,
                                        Comparator.nullsLast(
                                                Comparator.naturalOrder()
                                        )
                                )
                );
    }

    private String normalize(String text) {

        return text.strip()
                .toLowerCase(Locale.ROOT);
    }
}
