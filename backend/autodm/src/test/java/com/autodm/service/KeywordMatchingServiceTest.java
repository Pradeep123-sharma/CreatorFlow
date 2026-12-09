
package com.autodm.service;

import com.autodm.entity.AutomationRule;
import com.autodm.enums.MatchType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KeywordMatchingServiceTest {

    private KeywordMatchingService matchingService;

    @BeforeEach
    void setUp() {

        matchingService = new KeywordMatchingService();
    }

    private AutomationRule createRule(
            Long id,
            String keyword,
            MatchType matchType,
            int priority,
            boolean active
    ) {

        return AutomationRule.builder()
                .id(id)
                .name("Test Rule")
                .keyword(keyword)
                .matchType(matchType)
                .priority(priority)
                .active(active)
                .replyMessage("Thank you for your interest!")
                .build();
    }

    @Test
    void shouldMatchExactKeyword() {

        assertTrue(matchingService.matches(
                "LINK", "LINK", MatchType.EXACT
        ));
    }

    @Test
    void shouldMatchIgnoringCase() {

        assertTrue(matchingService.matches(
                "link", "LINK", MatchType.EXACT
        ));
    }

    @Test
    void shouldIgnoreLeadingAndTrailingWhitespace() {

        assertTrue(matchingService.matches(
                "  link  ", " LINK ", MatchType.EXACT
        ));
    }

    @Test
    void shouldRejectPartialExactMatch() {

        assertFalse(matchingService.matches(
                "Send me the link",
                "LINK",
                MatchType.EXACT
        ));
    }

    @Test
    void shouldMatchContainsKeyword() {

        assertTrue(matchingService.matches(
                "Please send me the link",
                "LINK",
                MatchType.CONTAINS
        ));
    }

    @Test
    void shouldRejectNonMatchingComment() {

        assertFalse(matchingService.matches(
                "Hello",
                "LINK",
                MatchType.CONTAINS
        ));
    }

    @Test
    void shouldRejectNullComment() {

        assertFalse(matchingService.matches(
                null, "LINK", MatchType.EXACT
        ));
    }

    @Test
    void shouldRejectNullKeyword() {

        assertFalse(matchingService.matches(
                "LINK", null, MatchType.EXACT
        ));
    }

    @Test
    void shouldRejectNullMatchType() {

        assertFalse(matchingService.matches(
                "LINK", "LINK", null
        ));
    }

    @Test
    void shouldRejectBlankKeyword() {

        assertFalse(matchingService.matches(
                "LINK", "   ", MatchType.CONTAINS
        ));
    }

    @Test
    void shouldRejectBlankComment() {

        assertFalse(matchingService.matches(
                "   ", "LINK", MatchType.EXACT
        ));
    }

    @Test
    void shouldSupportHindiKeywords() {

        assertTrue(matchingService.matches(
                "मुझे लिंक भेजो",
                "लिंक",
                MatchType.CONTAINS
        ));
    }

    @Test
    void shouldSupportEmojiKeywords() {

        assertTrue(matchingService.matches(
                "🔥", "🔥", MatchType.EXACT
        ));
    }

    @Test
    void shouldUseSubstringMatchingForContains() {

        assertTrue(matchingService.matches(
                "BLINK", "LINK", MatchType.CONTAINS
        ));
    }

    @Test
    void shouldSelectMatchingRule() {

        var rule = createRule(
                1L, "LINK", MatchType.EXACT, 100, true
        );

        var result = matchingService.findMatchingRule(
                List.of(rule), "link"
        );

        assertTrue(result.isPresent());

        assertEquals(1L, result.orElseThrow().getId());
    }

    @Test
    void shouldIgnoreInactiveRules() {

        var rule = createRule(
                1L, "LINK", MatchType.EXACT, 10, false
        );

        var result = matchingService.findMatchingRule(
                List.of(rule), "LINK"
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldSelectHighestPriorityRule() {

        var rule1 = createRule(
                1L, "LINK", MatchType.EXACT, 100, true
        );

        var rule2 = createRule(
                2L, "LINK", MatchType.EXACT, 10, true
        );

        var result = matchingService.findMatchingRule(
                List.of(rule1, rule2), "LINK"
        );

        assertEquals(2L, result.orElseThrow().getId());
    }

    @Test
    void shouldSelectLowestIdWhenPriorityIsEqual() {

        var rule1 = createRule(
                20L, "LINK", MatchType.EXACT, 10, true
        );

        var rule2 = createRule(
                10L, "LINK", MatchType.EXACT, 10, true
        );

        var result = matchingService.findMatchingRule(
                List.of(rule1, rule2), "LINK"
        );

        assertEquals(10L, result.orElseThrow().getId());
    }

    @Test
    void shouldIgnoreHigherPriorityNonMatchingRule() {

        var rule1 = createRule(
                1L, "PRICE", MatchType.EXACT, 1, true
        );

        var rule2 = createRule(
                2L, "LINK", MatchType.EXACT, 100, true
        );

        var result = matchingService.findMatchingRule(
                List.of(rule1, rule2), "LINK"
        );

        assertEquals(2L, result.orElseThrow().getId());
    }

    @Test
    void shouldReturnEmptyWhenNoRuleMatches() {

        var rule = createRule(
                1L, "LINK", MatchType.EXACT, 100, true
        );

        var result = matchingService.findMatchingRule(
                List.of(rule), "HELLO"
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldHandleEmptyRuleList() {

        assertTrue(matchingService.findMatchingRule(
                List.of(), "LINK"
        ).isEmpty());
    }

    @Test
    void shouldHandleNullRuleList() {

        assertTrue(matchingService.findMatchingRule(
                null, "LINK"
        ).isEmpty());
    }

    @Test
    void shouldHandleNullRulesInsideList() {

        var rule = createRule(
                1L, "LINK", MatchType.EXACT, 100, true
        );

        var result = matchingService.findMatchingRule(
                Arrays.asList(null, rule), "LINK"
        );

        assertEquals(1L, result.orElseThrow().getId());
    }

    @Test
    void shouldHandleNullCommentDuringRuleSelection() {

        var rule = createRule(
                1L, "LINK", MatchType.EXACT, 100, true
        );

        assertTrue(matchingService.findMatchingRule(
                List.of(rule), null
        ).isEmpty());
    }

    @Test
    void shouldPreferPersistedIdWhenPriorityIsEqual() {

        var unsavedRule = createRule(
                null, "LINK", MatchType.EXACT, 10, true
        );

        var savedRule = createRule(
                5L, "LINK", MatchType.EXACT, 10, true
        );

        var result = matchingService.findMatchingRule(
                List.of(unsavedRule, savedRule), "LINK"
        );

        assertEquals(5L, result.orElseThrow().getId());
    }
}
