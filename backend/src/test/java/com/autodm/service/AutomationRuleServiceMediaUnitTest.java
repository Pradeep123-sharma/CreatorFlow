package com.autodm.service;

import com.autodm.dto.AutomationKeywordRequest;
import com.autodm.dto.AutomationPublicReplyRequest;
import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.dto.UpdateAutomationRuleRequest;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.User;
import com.autodm.enums.MatchType;
import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AutomationRuleServiceMediaUnitTest {

    private AutomationRuleRepository ruleRepository;
    private InstagramAccountRepository accountRepository;
    private UserRepository userRepository;
    private EntityManager entityManager;
    private AutomationRuleCache ruleCache;
    private AutomationRuleService service;

    private User user;
    private InstagramAccount account;

    @BeforeEach
    void setUp() {
        ruleRepository = mock(AutomationRuleRepository.class);
        accountRepository = mock(InstagramAccountRepository.class);
        userRepository = mock(UserRepository.class);
        entityManager = mock(EntityManager.class);
        ruleCache = mock(AutomationRuleCache.class);

        service = new AutomationRuleService(
                ruleRepository,
                accountRepository,
                userRepository,
                entityManager,
                ruleCache
        );

        user = User.builder().id(1L).email("creator@example.com").build();
        account = InstagramAccount.builder()
                .id(10L)
                .user(user)
                .igUserId("17841400000000001")
                .username("creator_one")
                .build();

        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepository.findById(10L)).thenReturn(Optional.of(account));
        when(ruleRepository.saveAndFlush(any(AutomationRule.class))).thenAnswer(inv -> {
            AutomationRule rule = inv.getArgument(0);
            if (rule.getId() == null) {
                rule.setId(99L);
            }
            return rule;
        });
    }

    @Test
    void shouldCreateRuleWithMultipleMediaIdsAndDeduplicate() {
        var req = new CreateAutomationRuleRequest(
                10L,
                "Multi Reel Rule",
                "LINK",
                MatchType.EXACT,
                null,
                null,
                List.of("18000000000000001", "18000000000000002", "18000000000000001"),
                "Here is the link!",
                null,
                null,
                true,
                10
        );

        var response = service.createRule("creator@example.com", req);

        assertNull(response.mediaId());
        assertEquals(List.of("18000000000000001", "18000000000000002"), response.mediaIds());
        verify(ruleCache).evict(10L);
    }

    @Test
    void shouldPopulateSingleMediaIdAndMediaIdsWhenOneReelSelected() {
        var req = new CreateAutomationRuleRequest(
                10L,
                "Single Reel Rule",
                "LINK",
                MatchType.EXACT,
                null,
                null,
                List.of("18000000000000001"),
                "Here is the link!",
                null,
                null,
                true,
                10
        );

        var response = service.createRule("creator@example.com", req);

        assertEquals("18000000000000001", response.mediaId());
        assertEquals(List.of("18000000000000001"), response.mediaIds());
    }

    @Test
    void shouldUpdateRuleBetweenMultipleReelsAndAllReels() {
        AutomationRule existing = AutomationRule.builder()
                .id(55L)
                .instagramAccount(account)
                .name("Existing")
                .mediaId("18000000000000001")
                .active(true)
                .priority(10)
                .build();

        when(ruleRepository.findByIdAndInstagramAccount_User_Id(55L, 1L)).thenReturn(Optional.of(existing));

        var updateMulti = new UpdateAutomationRuleRequest(
                "Updated Multi",
                "LINK",
                MatchType.EXACT,
                null,
                null,
                List.of("18000000000000010", "18000000000000020"),
                "Updated reply",
                null,
                null,
                true,
                10
        );

        var multiResponse = service.updateRule("creator@example.com", 55L, updateMulti);
        assertNull(multiResponse.mediaId());
        assertEquals(List.of("18000000000000010", "18000000000000020"), multiResponse.mediaIds());

        var updateAll = new UpdateAutomationRuleRequest(
                "Updated All",
                "LINK",
                MatchType.EXACT,
                null,
                null,
                List.of(),
                "Updated reply",
                null,
                null,
                true,
                10
        );

        var allResponse = service.updateRule("creator@example.com", 55L, updateAll);
        assertNull(allResponse.mediaId());
        assertTrue(allResponse.mediaIds().isEmpty());
    }

    @Test
    void shouldRejectInvalidMediaIdInsideMediaIdsList() {
        var req = new CreateAutomationRuleRequest(
                10L,
                "Invalid Media",
                "LINK",
                MatchType.EXACT,
                null,
                null,
                List.of("18000000000000001", "not-a-numeric-id"),
                "Here is the link!",
                null,
                null,
                true,
                10
        );

        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.createRule("creator@example.com", req));
        assertEquals("Invalid Instagram media ID", ex.getMessage());
    }

    @Test
    void shouldAllowUpTo20KeywordsAndReject21Keywords() {
        List<AutomationKeywordRequest> twentyKeywords = IntStream.rangeClosed(1, 20)
                .mapToObj(i -> new AutomationKeywordRequest("kw" + i, MatchType.CONTAINS))
                .toList();

        var validReq = new CreateAutomationRuleRequest(
                10L, "20 Keywords", null, null, twentyKeywords, null, null,
                "Reply", null, null, null, true, 10
        );
        var created = service.createRule("creator@example.com", validReq);
        assertEquals(20, created.keywords().size());

        List<AutomationKeywordRequest> twentyOneKeywords = IntStream.rangeClosed(1, 21)
                .mapToObj(i -> new AutomationKeywordRequest("kw" + i, MatchType.CONTAINS))
                .toList();
        var invalidReq = new CreateAutomationRuleRequest(
                10L, "21 Keywords", null, null, twentyOneKeywords, null, null,
                "Reply", null, null, null, true, 10
        );
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.createRule("creator@example.com", invalidReq));
        assertEquals("Keywords must not exceed 20", ex.getMessage());
    }

    @Test
    void shouldAllowUpTo5PublicRepliesAndReject6PublicReplies() {
        List<AutomationPublicReplyRequest> fivePublicReplies = IntStream.rangeClosed(1, 5)
                .mapToObj(i -> new AutomationPublicReplyRequest("Public reply " + i))
                .toList();

        var validReq = new CreateAutomationRuleRequest(
                10L, "5 Public Replies", "LINK", MatchType.EXACT, null, null, null,
                "DM reply", null, fivePublicReplies, null, true, 10
        );
        var created = service.createRule("creator@example.com", validReq);
        assertEquals(5, created.publicReplies().size());
        assertEquals("Public reply 1", created.publicReplies().get(0).replyMessage());

        List<AutomationPublicReplyRequest> sixPublicReplies = IntStream.rangeClosed(1, 6)
                .mapToObj(i -> new AutomationPublicReplyRequest("Public reply " + i))
                .toList();
        var invalidReq = new CreateAutomationRuleRequest(
                10L, "6 Public Replies", "LINK", MatchType.EXACT, null, null, null,
                "DM reply", null, sixPublicReplies, null, true, 10
        );
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.createRule("creator@example.com", invalidReq));
        assertEquals("Public replies must not exceed 5", ex.getMessage());
    }

    @Test
    void shouldClearFollowGatePromptAndButtonLabelsWhenClearedOnUpdate() {
        AutomationRule existing = AutomationRule.builder()
                .id(55L)
                .instagramAccount(account)
                .name("Gated Rule")
                .active(true)
                .priority(10)
                .followGateEnabled(true)
                .followGateMessage("Follow First")
                .followGateFollowButtonTitle("Tap Follow")
                .followGateDoneButtonTitle("Done!")
                .build();

        when(ruleRepository.findByIdAndInstagramAccount_User_Id(55L, 1L))
                .thenReturn(Optional.of(existing));

        var updateReq = new UpdateAutomationRuleRequest(
                "Gated Rule",
                "LINK",
                MatchType.EXACT,
                null,
                null,
                null,
                "Here is the link!",
                null,
                null,
                null,
                true,
                10,
                true,
                null,
                null,
                null
        );

        var updated = service.updateRule("creator@example.com", 55L, updateReq);

        assertTrue(updated.followGateEnabled());
        assertNull(updated.followGateMessage());
        assertNull(updated.followGateFollowButtonTitle());
        assertNull(updated.followGateDoneButtonTitle());
    }
}
