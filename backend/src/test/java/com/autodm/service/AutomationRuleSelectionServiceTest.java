package com.autodm.service;

import com.autodm.dto.AutomationKeywordRequest;
import com.autodm.dto.AutomationReplyVariantRequest;
import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.ResolvedCommentEvent;

import com.autodm.entity.User;

import com.autodm.enums.MatchType;
import com.autodm.enums.WebhookEventStatus;

import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.UserRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AutomationRuleSelectionServiceTest {

    @Autowired
    private AutomationRuleSelectionService selectionService;

    @Autowired
    private AutomationRuleService ruleService;

    @Autowired
    private InstagramWebhookEventService eventService;

    @Autowired
    private InstagramAccountService accountService;

    @Autowired
    private AutomationRuleRepository ruleRepository;

    @Autowired
    private InstagramWebhookEventRepository eventRepository;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private com.autodm.repository.SubscriptionPlanRepository planRepository;

    @Autowired
    private com.autodm.repository.PlanEntitlementRepository entitlementRepository;

    @Autowired
    private com.autodm.service.SubscriptionService subscriptionService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    private String emailA;
    private String emailB;

    private String igAccountIdA;
    private String igAccountIdB;

    private Long userIdA;
    private Long userIdB;

    private Long accountIdA;
    private Long accountIdB;

    private static final String MEDIA_ID = "123456789";

    private static final String OTHER_MEDIA_ID = "987654321";


    @BeforeEach
    void setUp() throws SQLException {
        com.autodm.TestDatabaseGuard.assertTestDatabase(dataSource);

        emailA = "selection-a-" + UUID.randomUUID()
                + "@example.com";

        emailB = "selection-b-" + UUID.randomUUID()
                + "@example.com";

        igAccountIdA = "ig-" + UUID.randomUUID();

        igAccountIdB = "ig-" + UUID.randomUUID();

        userIdA = createUser(emailA);

        userIdB = createUser(emailB);

        com.autodm.TestPlanHelper.grantFullTestPlan(
                planRepository, entitlementRepository, subscriptionService, userIdA, userIdB
        );

        accountIdA = createAccount(
                emailA, igAccountIdA, "customer_a"
        );

        accountIdB = createAccount(
                emailB, igAccountIdB, "customer_b"
        );
    }


    private Long createUser(String email) {

        return userRepository.saveAndFlush(
                User.builder()
                        .email(email)
                        .passwordHash("dummy-test-password")
                        .build()
        ).getId();
    }


    private Long createAccount(
            String email,
            String igAccountId,
            String username
    ) {

        accountService.saveAccount(
                email,
                igAccountId,
                username,
                "dummy-test-access-token",
                null
        );

        accountRepository.flush();

        return accountRepository
                .findByIgUserId(igAccountId)
                .orElseThrow()
                .getId();
    }


    private Long createRule(
            String email,
            Long accountId,
            String keyword,
            MatchType matchType,
            String mediaId,
            boolean active,
            int priority
    ) {

        var response = ruleService.createRule(
                email,
                new CreateAutomationRuleRequest(
                        accountId,
                        "Test Automation",
                        keyword,
                        matchType,
                        mediaId,
                        "Here is the requested information.",
                        active,
                        priority
                )
        );

        return response.id();
    }


    private Long createOlderRule(
            String email,
            Long accountId,
            String keyword,
            MatchType matchType,
            String mediaId,
            boolean active,
            int priority
    ) {

        Long ruleId = createRule(
                email,
                accountId,
                keyword,
                matchType,
                mediaId,
                active,
                priority
        );

        entityManager.flush();

        entityManager.createNativeQuery("""
                UPDATE automation_rules
                SET created_at = '2025-01-01 10:00:00'
                WHERE id = :ruleId
                """)
                .setParameter("ruleId", ruleId)
                .executeUpdate();

        entityManager.clear();

        return ruleId;
    }


    private Long createEvent(
            String commentText,
            String mediaId
    ) {

        String commentId = "comment-" + UUID.randomUUID();

        var event = new InstagramCommentEvent(
                igAccountIdA,
                commentId,
                commentText,
                "commenter123",
                "test_commenter",
                mediaId,
                1735729200L
        );

        var resolvedEvent = new ResolvedCommentEvent(
                accountIdA,
                userIdA,
                event
        );

        eventService.storeEvents(
                List.of(resolvedEvent)
        );

        entityManager.flush();

        Long eventId = eventRepository.findAll()
                .stream()
                .filter(item ->
                        commentId.equals(item.getCommentId())
                )
                .findFirst()
                .orElseThrow()
                .getId();

        entityManager.createNativeQuery("""
                UPDATE instagram_webhook_events
                SET created_at = '2025-01-01 11:00:00'
                WHERE id = :eventId
                """)
                .setParameter("eventId", eventId)
                .executeUpdate();

        entityManager.clear();

        return eventId;
    }


    @Test
    void shouldSelectExactMatchingRule() {

        Long ruleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent("LINK", MEDIA_ID);

        var selected = selectionService
                .selectRule(eventId)
                .orElseThrow();

        assertEquals(ruleId, selected.ruleId());

        assertEquals(userIdA, selected.userId());

        assertEquals(
                accountIdA,
                selected.instagramAccountId()
        );

        assertEquals(
                igAccountIdA,
                selected.igAccountId()
        );

        assertEquals(MEDIA_ID, selected.mediaId());

        assertEquals(
                "Here is the requested information.",
                selected.replyMessage()
        );

        assertNotNull(selected.commentId());
    }


    @Test
    void shouldSelectContainsMatchingRule() {

        Long ruleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.CONTAINS,
                null, true, 100
        );

        Long eventId = createEvent(
                "Please send me the link",
                MEDIA_ID
        );

        assertEquals(
                ruleId,
                selectionService.selectRule(eventId)
                        .orElseThrow()
                        .ruleId()
        );
    }


    @Test
    void shouldMatchCaseInsensitiveComment() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "  link  ", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isPresent()
        );
    }


    @Test
    void shouldReturnEmptyWhenKeywordDoesNotMatch() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "PRICE", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldReturnEmptyWhenNoRulesExist() {

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldIgnoreDisabledRule() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, false, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldSelectGlobalRuleForAnyPost() {

        Long ruleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", OTHER_MEDIA_ID
        );

        assertEquals(
                ruleId,
                selectionService.selectRule(eventId)
                        .orElseThrow()
                        .ruleId()
        );
    }


    @Test
    void shouldSelectMatchingPostSpecificRule() {

        Long ruleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                MEDIA_ID, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertEquals(
                ruleId,
                selectionService.selectRule(eventId)
                        .orElseThrow()
                        .ruleId()
        );
    }


    @Test
    void shouldIgnoreRuleForDifferentPost() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                OTHER_MEDIA_ID, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldSelectHighestPriorityRule() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long preferredRuleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                MEDIA_ID, true, 10
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertEquals(
                preferredRuleId,
                selectionService.selectRule(eventId)
                        .orElseThrow()
                        .ruleId()
        );
    }


    @Test
    void shouldSelectLowerIdWhenPriorityIsEqual() {

        Long firstRuleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertEquals(
                firstRuleId,
                selectionService.selectRule(eventId)
                        .orElseThrow()
                        .ruleId()
        );
    }


    @Test
    void shouldNeverSelectAnotherCustomerRule() {

        createOlderRule(
                emailB, accountIdB,
                "LINK", MatchType.EXACT,
                null, true, 1
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldSelectOnlyOwnedAccountRule() {

        createOlderRule(
                emailB, accountIdB,
                "LINK", MatchType.EXACT,
                null, true, 1
        );

        Long ownedRuleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertEquals(
                ownedRuleId,
                selectionService.selectRule(eventId)
                        .orElseThrow()
                        .ruleId()
        );
    }


    @Test
    void shouldIgnoreRuleCreatedAfterEvent() {

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        createRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldSelectOlderEligibleRuleInsteadOfNewRule() {

        Long olderRuleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        createRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 1
        );

        assertEquals(
                olderRuleId,
                selectionService.selectRule(eventId)
                        .orElseThrow()
                        .ruleId()
        );
    }


    @Test
    void shouldIgnoreRuleWithSameTimestampAsEvent() {

        Long ruleId = createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        entityManager.createNativeQuery("""
                UPDATE automation_rules
                SET created_at = '2025-01-01 11:00:00'
                WHERE id = :ruleId
                """)
                .setParameter("ruleId", ruleId)
                .executeUpdate();

        entityManager.clear();

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldIgnoreProcessedEvent() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        var event = eventRepository.findById(eventId)
                .orElseThrow();

        event.setStatus(WebhookEventStatus.PROCESSED);

        eventRepository.saveAndFlush(event);

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldIgnoreBlankComment() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "   ", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldIgnoreNullComment() {

        Long eventId = createEvent(
                null, MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldRejectInvalidEventId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> selectionService.selectRule(null)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> selectionService.selectRule(-1L)
        );
    }


    @Test
    void shouldRejectUnknownEvent() {

        assertThrows(
                IllegalArgumentException.class,
                () -> selectionService.selectRule(
                        Long.MAX_VALUE
                )
        );
    }


    @Test
    void shouldRejectEventWithWrongOwner() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        entityManager.createNativeQuery("""
                UPDATE instagram_webhook_events
                SET user_id = :userId
                WHERE id = :eventId
                """)
                .setParameter("userId", userIdB)
                .setParameter("eventId", eventId)
                .executeUpdate();

        entityManager.clear();

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldRejectEventWithWrongInstagramIdentity() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        entityManager.createNativeQuery("""
                UPDATE instagram_webhook_events
                SET ig_account_id = :igAccountId
                WHERE id = :eventId
                """)
                .setParameter(
                        "igAccountId", igAccountIdB
                )
                .setParameter("eventId", eventId)
                .executeUpdate();

        entityManager.clear();

        assertTrue(
                selectionService.selectRule(eventId)
                        .isEmpty()
        );
    }


    @Test
    void shouldNotModifyWebhookEventStatus() {

        createOlderRule(
                emailA, accountIdA,
                "LINK", MatchType.EXACT,
                null, true, 100
        );

        Long eventId = createEvent(
                "LINK", MEDIA_ID
        );

        assertTrue(
                selectionService.selectRule(eventId)
                        .isPresent()
        );

        entityManager.clear();

        var event = eventRepository.findById(eventId)
                .orElseThrow();

        assertEquals(
                WebhookEventStatus.PENDING,
                event.getStatus()
        );

        assertEquals(0, event.getRetryCount());

        assertNull(event.getProcessedAt());
    }

    @Test
    void shouldSelectMultiKeywordRuleWhenSecondaryKeywordMatches() {

        var created = ruleService.createRule(
                emailA,
                new CreateAutomationRuleRequest(
                        accountIdA,
                        "Multi Keyword Rule",
                        null,
                        null,
                        List.of(
                                new AutomationKeywordRequest("LINK", MatchType.EXACT),
                                new AutomationKeywordRequest("PRICE", MatchType.CONTAINS)
                        ),
                        null,
                        "Here is the requested information.",
                        true,
                        100
                )
        );

        entityManager.flush();
        entityManager.createNativeQuery("""
                UPDATE automation_rules
                SET created_at = '2025-01-01 10:00:00'
                WHERE id = :ruleId
                """)
                .setParameter("ruleId", created.id())
                .executeUpdate();
        entityManager.clear();

        Long eventId = createEvent("Please share the price list", MEDIA_ID);

        var selected = selectionService.selectRule(eventId).orElseThrow();

        assertEquals(created.id(), selected.ruleId());
        assertNotNull(selected.replyVariantId());
    }

    @Test
    void shouldSelectActiveReplyVariantAndSkipInactiveOnes() {

        var created = ruleService.createRule(
                emailA,
                new CreateAutomationRuleRequest(
                        accountIdA,
                        "Variant Selection Rule",
                        "LINK",
                        MatchType.EXACT,
                        null,
                        null,
                        null,
                        List.of(
                                new AutomationReplyVariantRequest("Inactive first", 5, 0, false),
                                new AutomationReplyVariantRequest("Active second", 2, 1, true)
                        ),
                        true,
                        100
                )
        );

        entityManager.flush();
        entityManager.createNativeQuery("""
                UPDATE automation_rules
                SET created_at = '2025-01-01 10:00:00'
                WHERE id = :ruleId
                """)
                .setParameter("ruleId", created.id())
                .executeUpdate();
        entityManager.clear();

        Long eventId = createEvent("LINK", MEDIA_ID);
        var selected = selectionService.selectRule(eventId).orElseThrow();

        assertEquals(created.id(), selected.ruleId());
        assertEquals(created.replyVariants().get(1).id(), selected.replyVariantId());
        assertEquals("Active second", selected.replyMessage());
    }

    @Test
    void storyRequiresExplicitMatchingMediaEvenWithHigherPriorityGlobalRule() {
        createOlderRule(emailA, accountIdA, "LINK", MatchType.EXACT, null, true, 500);
        Long id = createEvent("LINK", MEDIA_ID);
        var event = eventRepository.findById(id).orElseThrow();
        event.setCommentId(StoryReply.key(UUID.randomUUID().toString()));
        eventRepository.saveAndFlush(event);
        assertTrue(selectionService.selectRule(id).isEmpty());
        Long ruleId = createOlderRule(emailA, accountIdA, "LINK", MatchType.EXACT, MEDIA_ID, true, 100);
        assertEquals(ruleId, selectionService.selectRule(id).orElseThrow().ruleId());
    }
}
