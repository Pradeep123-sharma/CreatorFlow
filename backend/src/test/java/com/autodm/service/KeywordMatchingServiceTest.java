
package com.autodm.service;

import com.autodm.entity.AutomationKeyword;
import com.autodm.entity.AutomationReplyVariant;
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
        AutomationKeyword keywordEntry = AutomationKeyword.builder()
                .keyword(keyword)
                .matchType(matchType)
                .build();

        return AutomationRule.builder()
                .id(id)
                .name("Test Rule")
                .keywords(List.of(keywordEntry))
                .priority(priority)
                .active(active)
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .replyMessage("Thank you for your interest!")
                                .build()
                ))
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

    @Test
    void shouldMatchAnyKeywordOnMultiKeywordRule() {

        var rule = AutomationRule.builder()
                .id(7L)
                .name("Multi-keyword Rule")
                .keywords(List.of(
                        AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build(),
                        AutomationKeyword.builder().keyword("PRICE").matchType(MatchType.CONTAINS).build()
                ))
                .priority(10)
                .active(true)
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .replyMessage("Details sent!")
                                .build()
                ))
                .build();

        assertEquals(7L, matchingService.findMatchingRule(List.of(rule), "link").orElseThrow().getId());
        assertEquals(7L, matchingService.findMatchingRule(List.of(rule), "What is the price?").orElseThrow().getId());
        assertTrue(matchingService.findMatchingRule(List.of(rule), "Send me link please").isEmpty());
    }

    @Test
    void shouldNotMatchRuleWithNoKeywords() {

        var rule = AutomationRule.builder()
                .id(8L)
                .name("Empty Keywords Rule")
                .keywords(List.of())
                .priority(10)
                .active(true)
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .replyMessage("Details sent!")
                                .build()
                ))
                .build();

        assertFalse(matchingService.matchesAnyKeyword(rule, "LINK"));
        assertTrue(matchingService.findMatchingRule(List.of(rule), "LINK").isEmpty());
    }

    @Test
    void shouldMatchPlanExamplesAndStripEmojisAndPunctuation() {
        assertTrue(matchingService.matches("LINK", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("LINK 🔥🔥!!", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("...link?? 🙌", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("link pls", "LINK", MatchType.CONTAINS));
        assertTrue(matchingService.matches("Ink", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("Ink pls 🙏", "LINK", MatchType.CONTAINS));
    }

    @Test
    void shouldCollapseRepeatedLetters() {
        assertTrue(matchingService.matches("linnnkkk", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("please send liiiinkkkk 🔥", "LINK", MatchType.CONTAINS));
        assertTrue(matchingService.matches("freeeee", "FREE", MatchType.EXACT));
    }

    @Test
    void shouldHandlePluralVariations() {
        assertTrue(matchingService.matches("links", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("send me the links pls", "LINK", MatchType.CONTAINS));
        assertTrue(matchingService.matches("stories", "STORY", MatchType.EXACT));
        assertTrue(matchingService.matches("courses", "COURSE", MatchType.EXACT));
    }

    @Test
    void shouldMatchFuzzyWithLengthBasedThreshold() {
        // Length 4..6 -> edit distance 1 allowed
        assertTrue(matchingService.matches("lnk", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("Ink", "LINK", MatchType.EXACT));
        assertTrue(matchingService.matches("lik", "LINK", MatchType.EXACT));
        // Length >= 7 -> edit distance 2 allowed
        assertTrue(matchingService.matches("templete", "TEMPLATE", MatchType.EXACT));
        assertTrue(matchingService.matches("tmeplate", "TEMPLATE", MatchType.EXACT));
        assertTrue(matchingService.matches("dwnload", "DOWNLOAD", MatchType.EXACT));
    }

    @Test
    void shouldMatchHinglishSpellingVariants() {
        assertTrue(matchingService.matches("bhejdo", "bhejo", MatchType.EXACT));
        assertTrue(matchingService.matches("link bhejiye pls", "bhejo", MatchType.CONTAINS));
        assertTrue(matchingService.matches("chaiye", "chahiye", MatchType.EXACT));
        assertTrue(matchingService.matches("course kese milega", "kaise", MatchType.CONTAINS));
        assertTrue(matchingService.matches("price btado bhaiya", "batao", MatchType.CONTAINS));
        assertTrue(matchingService.matches("vedio plz", "video", MatchType.CONTAINS));
    }

    @Test
    void shouldRejectFalsePositiveCases() {
        // Short keywords (len <= 3) must not fuzzy match
        assertFalse(matchingService.matches("pm", "DM", MatchType.EXACT));
        assertFalse(matchingService.matches("car", "CAT", MatchType.EXACT));
        assertFalse(matchingService.matches("in", "LINK", MatchType.EXACT));
        assertFalse(matchingService.matches("hi", "LINK", MatchType.CONTAINS));
        // Edit distance > threshold for 4..6 length words
        assertFalse(matchingService.matches("think", "LINK", MatchType.EXACT));
        assertFalse(matchingService.matches("think about it", "LINK", MatchType.CONTAINS));
        assertFalse(matchingService.matches("drink water", "LINK", MatchType.CONTAINS));
        assertFalse(matchingService.matches("like this reel", "LINK", MatchType.CONTAINS));
        assertFalse(matchingService.matches("look nice", "LINK", MatchType.CONTAINS));
        assertFalse(matchingService.matches("hello", "LINK", MatchType.EXACT));
        assertFalse(matchingService.matches("link pls", "LINK", MatchType.EXACT));
        assertFalse(matchingService.matches("emoji only 🙌🔥", "LINK", MatchType.CONTAINS));
    }
}
