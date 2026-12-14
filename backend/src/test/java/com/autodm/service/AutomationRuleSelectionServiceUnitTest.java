package com.autodm.service;

import com.autodm.entity.AutomationDmCard;
import com.autodm.entity.AutomationKeyword;
import com.autodm.entity.AutomationPublicReply;
import com.autodm.entity.AutomationReplyVariant;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.AutomationRuleMedia;
import com.autodm.entity.DmCardButton;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.entity.User;
import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
import com.autodm.enums.MatchType;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AutomationRuleSelectionServiceUnitTest {

    private AutomationRuleRepository ruleRepository;
    private InstagramWebhookEventRepository eventRepository;
    private AutomationRuleSelectionService selectionService;

    private User user;
    private InstagramAccount account;

    @BeforeEach
    void setUp() {
        ruleRepository = mock(AutomationRuleRepository.class);
        eventRepository = mock(InstagramWebhookEventRepository.class);
        selectionService = new AutomationRuleSelectionService(
                ruleRepository,
                eventRepository,
                new KeywordMatchingService(),
                new AutomationRuleCache(0)
        );

        user = User.builder().id(10L).email("creator@example.com").build();
        account = InstagramAccount.builder()
                .id(20L)
                .user(user)
                .igUserId("17841400000000001")
                .username("creator")
                .build();
    }

    private InstagramWebhookEvent buildEvent(Long eventId, String commentText) {
        return InstagramWebhookEvent.builder()
                .id(eventId)
                .user(user)
                .instagramAccount(account)
                .igAccountId(account.getIgUserId())
                .commentId("179000000000000" + eventId)
                .commentText(commentText)
                .commenterId("12345")
                .mediaId("18000000000000001")
                .status(WebhookEventStatus.PENDING)
                .createdAt(Instant.parse("2025-01-01T11:00:00Z"))
                .build();
    }

    @Test
    void shouldSelectOnlyActiveVariantAndStayDeterministicForSameEvent() {
        AutomationReplyVariant inactive = AutomationReplyVariant.builder()
                .id(101L).replyMessage("Inactive variant").weight(10).position(0).active(false).build();
        AutomationReplyVariant variantA = AutomationReplyVariant.builder()
                .id(102L).replyMessage("Reply A").weight(1).position(1).active(true).build();
        AutomationReplyVariant variantB = AutomationReplyVariant.builder()
                .id(103L).replyMessage("Reply B").weight(1).position(2).active(true).build();

        AutomationRule rule = AutomationRule.builder()
                .id(5L)
                .instagramAccount(account)
                .name("Multi Variant Rule")
                .keywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()))
                .replyVariants(List.of(inactive, variantA, variantB))
                .active(true)
                .priority(10)
                .createdAt(Instant.parse("2025-01-01T10:00:00Z"))
                .build();

        InstagramWebhookEvent event = buildEvent(42L, "LINK");
        when(eventRepository.findById(42L)).thenReturn(Optional.of(event));
        when(ruleRepository.findActiveRulesForAccount(20L, 10L)).thenReturn(List.of(rule));

        var first = selectionService.selectRule(42L).orElseThrow();
        var second = selectionService.selectRule(42L).orElseThrow();

        assertEquals(first, second, "Repeat selection for same event must be deterministic for hasRuleChanged");
        assertNotEquals(101L, first.replyVariantId());
        assertTrue(first.replyVariantId().equals(102L) || first.replyVariantId().equals(103L));
        assertTrue(first.replyMessage().equals("Reply A") || first.replyMessage().equals("Reply B"));
    }

    @Test
    void shouldDistributeSelectionsAcrossVariantsByWeight() {
        AutomationReplyVariant heavy = AutomationReplyVariant.builder()
                .id(201L).replyMessage("Heavy reply").weight(3).position(0).active(true).build();
        AutomationReplyVariant light = AutomationReplyVariant.builder()
                .id(202L).replyMessage("Light reply").weight(1).position(1).active(true).build();

        AutomationRule rule = AutomationRule.builder()
                .id(9L)
                .instagramAccount(account)
                .name("Weighted Variants")
                .keywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()))
                .replyVariants(List.of(heavy, light))
                .active(true)
                .priority(10)
                .createdAt(Instant.parse("2025-01-01T10:00:00Z"))
                .build();

        Map<Long, Integer> counts = new HashMap<>();
        for (long eventId = 1L; eventId <= 200L; eventId++) {
            var selected = selectionService.selectReplyVariant(rule, eventId).orElseThrow();
            counts.merge(selected.getId(), 1, Integer::sum);
        }

        int heavyCount = counts.getOrDefault(201L, 0);
        int lightCount = counts.getOrDefault(202L, 0);
        assertEquals(200, heavyCount + lightCount);
        assertTrue(heavyCount > lightCount, "Higher-weight variant should be selected more often");
        assertTrue(lightCount > 0, "Lower-weight active variant should still be selected");
    }

    @Test
    void shouldSkipRuleWithNoActiveVariantsAndFallbackToNextEligibleRule() {
        AutomationRule noActiveVariants = AutomationRule.builder()
                .id(1L)
                .instagramAccount(account)
                .name("Disabled Variants Rule")
                .keywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()))
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .id(301L).replyMessage("Disabled").weight(1).position(0).active(false).build()
                ))
                .active(true)
                .priority(1)
                .createdAt(Instant.parse("2025-01-01T10:00:00Z"))
                .build();

        AutomationRule fallbackRule = AutomationRule.builder()
                .id(2L)
                .instagramAccount(account)
                .name("Active Fallback Rule")
                .keywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()))
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .id(302L).replyMessage("Active fallback").weight(1).position(0).active(true).build()
                ))
                .active(true)
                .priority(10)
                .createdAt(Instant.parse("2025-01-01T10:00:00Z"))
                .build();

        InstagramWebhookEvent event = buildEvent(77L, "LINK");
        when(eventRepository.findById(77L)).thenReturn(Optional.of(event));
        when(ruleRepository.findActiveRulesForAccount(20L, 10L)).thenReturn(List.of(noActiveVariants, fallbackRule));

        var selected = selectionService.selectRule(77L).orElseThrow();

        assertEquals(2L, selected.ruleId());
        assertEquals(302L, selected.replyVariantId());
        assertEquals("Active fallback", selected.replyMessage());
    }

    @Test
    void shouldPreferActiveDmCardAndFallbackToVariantsWhenCardInactive() {
        AutomationDmCard activeCard = AutomationDmCard.builder()
                .id(501L)
                .templateType(DmCardTemplateType.GENERIC)
                .title("Free Guide")
                .subtitle("Click below")
                .active(true)
                .buttons(List.of(
                        DmCardButton.builder()
                                .id(1L).buttonType(DmCardButtonType.WEB_URL)
                                .title("Second").url("https://example.com/2").position(1).build(),
                        DmCardButton.builder()
                                .id(2L).buttonType(DmCardButtonType.WEB_URL)
                                .title("First").url("https://example.com/1").position(0).build()
                ))
                .build();

        AutomationReplyVariant fallbackVariant = AutomationReplyVariant.builder()
                .id(601L).replyMessage("Fallback text").weight(1).position(0).active(true).build();

        AutomationRule cardRule = AutomationRule.builder()
                .id(15L)
                .instagramAccount(account)
                .name("Card Rule")
                .keywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()))
                .replyVariants(List.of(fallbackVariant))
                .dmCard(activeCard)
                .active(true)
                .priority(10)
                .createdAt(Instant.parse("2025-01-01T10:00:00Z"))
                .build();

        InstagramWebhookEvent event = buildEvent(88L, "LINK");
        when(eventRepository.findById(88L)).thenReturn(Optional.of(event));
        when(ruleRepository.findActiveRulesForAccount(20L, 10L)).thenReturn(List.of(cardRule));

        var selectedWithCard = selectionService.selectRule(88L).orElseThrow();
        assertNull(selectedWithCard.replyVariantId());
        assertEquals(501L, selectedWithCard.dmCardId());
        assertEquals("Free Guide", selectedWithCard.replyMessage());
        assertNotNull(selectedWithCard.dmCard());
        assertEquals("First", selectedWithCard.dmCard().buttons().get(0).title());
        assertEquals("Second", selectedWithCard.dmCard().buttons().get(1).title());

        activeCard.setActive(false);
        var selectedFallback = selectionService.selectRule(88L).orElseThrow();
        assertNull(selectedFallback.dmCardId());
        assertNull(selectedFallback.dmCard());
        assertEquals(601L, selectedFallback.replyVariantId());
        assertEquals("Fallback text", selectedFallback.replyMessage());
    }

    @Test
    void shouldMatchRuleTargetingMultipleSpecificMediaIds() {
        AutomationRule multiReelRule = AutomationRule.builder()
                .id(25L)
                .instagramAccount(account)
                .name("Multi Reel Rule")
                .keywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()))
                .targetMedia(List.of(
                        AutomationRuleMedia.builder().mediaId("18000000000000001").build(),
                        AutomationRuleMedia.builder().mediaId("18000000000000002").build()
                ))
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .id(701L).replyMessage("Selected reel reply").weight(1).position(0).active(true).build()
                ))
                .active(true)
                .priority(10)
                .createdAt(Instant.parse("2025-01-01T10:00:00Z"))
                .build();

        when(ruleRepository.findActiveRulesForAccount(20L, 10L)).thenReturn(List.of(multiReelRule));

        InstagramWebhookEvent matchingEvent = buildEvent(91L, "LINK");
        matchingEvent.setMediaId("18000000000000002");
        when(eventRepository.findById(91L)).thenReturn(Optional.of(matchingEvent));

        assertTrue(selectionService.selectRule(91L).isPresent());

        InstagramWebhookEvent nonMatchingEvent = buildEvent(92L, "LINK");
        nonMatchingEvent.setMediaId("18000000000000999");
        when(eventRepository.findById(92L)).thenReturn(Optional.of(nonMatchingEvent));

        assertTrue(selectionService.selectRule(92L).isEmpty());
    }

    @Test
    void shouldDeterministicallySelectActivePublicReplyForEvent() {
        AutomationRule rule = AutomationRule.builder()
                .id(35L)
                .instagramAccount(account)
                .name("Public Reply Rule")
                .keywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()))
                .replyVariants(List.of(
                        AutomationReplyVariant.builder()
                                .id(801L).replyMessage("DM link").weight(1).position(0).active(true).build()
                ))
                .publicReplies(List.of(
                        AutomationPublicReply.builder()
                                .id(901L).replyMessage("Inactive public").position(0).active(false).build(),
                        AutomationPublicReply.builder()
                                .id(902L).replyMessage("Check your DM!").position(1).active(true).build(),
                        AutomationPublicReply.builder()
                                .id(903L).replyMessage("Sent it over!").position(2).active(true).build()
                ))
                .active(true)
                .priority(10)
                .createdAt(Instant.parse("2025-01-01T10:00:00Z"))
                .build();

        InstagramWebhookEvent event = buildEvent(95L, "LINK");
        when(eventRepository.findById(95L)).thenReturn(Optional.of(event));
        when(ruleRepository.findActiveRulesForAccount(20L, 10L)).thenReturn(List.of(rule));

        var first = selectionService.selectRule(95L).orElseThrow();
        var second = selectionService.selectRule(95L).orElseThrow();

        assertEquals(first, second);
        assertNotEquals(901L, first.publicReplyId());
        assertTrue(first.publicReplyId().equals(902L) || first.publicReplyId().equals(903L));
        assertTrue(first.publicReplyMessage().equals("Check your DM!") || first.publicReplyMessage().equals("Sent it over!"));
    }
}
