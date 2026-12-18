package com.autodm.service;

import com.autodm.dto.AutomationKeywordRequest;
import com.autodm.dto.AutomationReplyVariantRequest;
import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.dto.DmCardButtonRequest;
import com.autodm.dto.DmCardRequest;
import com.autodm.dto.UpdateAutomationRuleRequest;

import com.autodm.entity.User;
import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
import com.autodm.enums.MatchType;

import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;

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
class AutomationRuleServiceTest {

    @Autowired
    private AutomationRuleService ruleService;

    @Autowired
    private AutomationRuleRepository ruleRepository;

    @Autowired
    private InstagramAccountService accountService;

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
    private DataSource dataSource;

    private String emailA;
    private String emailB;

    private Long accountIdA;
    private Long accountIdB;


    @BeforeEach
    void setUp() throws SQLException {
        com.autodm.TestDatabaseGuard.assertTestDatabase(dataSource);

        emailA = "customer-a-" + UUID.randomUUID()
                + "@example.com";

        emailB = "customer-b-" + UUID.randomUUID()
                + "@example.com";

        accountIdA = createCustomerAccount(
                emailA, "customer_a"
        );

        accountIdB = createCustomerAccount(
                emailB, "customer_b"
        );
    }


    private Long createCustomerAccount(
            String email,
            String username
    ) {

        User user = User.builder()
                .email(email)
                .passwordHash("dummy-test-password-hash")
                .build();

        userRepository.saveAndFlush(user);
        com.autodm.TestPlanHelper.grantFullTestPlan(
                planRepository, entitlementRepository, subscriptionService, user.getId()
        );

        String igUserId = "ig-" + UUID.randomUUID();

        accountService.saveAccount(
                email,
                igUserId,
                username,
                "dummy-test-access-token",
                null
        );

        accountRepository.flush();

        return accountRepository
                .findByIgUserId(igUserId)
                .orElseThrow()
                .getId();
    }


    private CreateAutomationRuleRequest createRequest(
            Long accountId
    ) {

        return new CreateAutomationRuleRequest(
                accountId,
                "Product Link Automation",
                "LINK",
                MatchType.EXACT,
                null,
                "Thanks for your interest!",
                true,
                100
        );
    }


    private UpdateAutomationRuleRequest updateRequest() {

        return new UpdateAutomationRuleRequest(
                "Updated Automation",
                "PRICE",
                MatchType.CONTAINS,
                "123456789",
                "Here is the requested price.",
                false,
                10
        );
    }


    @Test
    void shouldCreateAutomationRule() {

        var response = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        assertNotNull(response.id());

        assertEquals(
                accountIdA,
                response.instagramAccountId()
        );

        assertEquals(
                "Product Link Automation",
                response.name()
        );

        assertEquals("LINK", response.keyword());

        assertEquals(
                MatchType.EXACT,
                response.matchType()
        );

        assertTrue(response.active());

        assertEquals(100, response.priority());

        assertNotNull(response.createdAt());

        assertNotNull(response.updatedAt());

        assertTrue(
                ruleRepository.existsById(response.id())
        );
    }


    @Test
    void shouldApplyDefaultValues() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Default Rule",
                "LINK",
                null,
                null,
                "Thank you!",
                null,
                null
        );

        var response = ruleService.createRule(
                emailA, request
        );

        assertEquals(
                MatchType.EXACT,
                response.matchType()
        );

        assertTrue(response.active());

        assertEquals(100, response.priority());

        assertNull(response.mediaId());
    }


    @Test
    void shouldCreatePostSpecificRule() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Post Specific Rule",
                "LINK",
                MatchType.EXACT,
                "123456789",
                "Thank you!",
                true,
                10
        );

        var response = ruleService.createRule(
                emailA, request
        );

        assertEquals(
                "123456789",
                response.mediaId()
        );
    }


    @Test
    void shouldGetSingleRule() {

        var created = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        var response = ruleService.getRule(
                emailA,
                created.id()
        );

        assertEquals(created.id(), response.id());

        assertEquals("LINK", response.keyword());
    }


    @Test
    void shouldReturnOnlyCustomerOwnedRules() {

        var ruleA = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        ruleService.createRule(
                emailB,
                createRequest(accountIdB)
        );

        var rules = ruleService.getRules(emailA);

        assertEquals(1, rules.size());

        assertEquals(
                ruleA.id(),
                rules.get(0).id()
        );
    }


    @Test
    void shouldReturnAccountSpecificRules() {

        Long secondAccountId = createAdditionalAccount();

        var firstRule = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        ruleService.createRule(
                emailA,
                createRequest(secondAccountId)
        );

        var rules = ruleService.getAccountRules(
                emailA,
                accountIdA
        );

        assertEquals(1, rules.size());

        assertEquals(
                firstRule.id(),
                rules.get(0).id()
        );
    }


    private Long createAdditionalAccount() {

        String igUserId = "ig-" + UUID.randomUUID();

        accountService.saveAccount(
                emailA,
                igUserId,
                "customer_a_second_account",
                "dummy-test-access-token",
                null
        );

        accountRepository.flush();

        return accountRepository
                .findByIgUserId(igUserId)
                .orElseThrow()
                .getId();
    }


    @Test
    void shouldReturnEmptyListWhenNoRulesExist() {

        assertTrue(
                ruleService.getRules(emailA).isEmpty()
        );
    }


    @Test
    void shouldUpdateAutomationRule() {

        var created = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        var updated = ruleService.updateRule(
                emailA,
                created.id(),
                updateRequest()
        );

        assertEquals(created.id(), updated.id());

        assertEquals(
                accountIdA,
                updated.instagramAccountId()
        );

        assertEquals(
                "Updated Automation",
                updated.name()
        );

        assertEquals("PRICE", updated.keyword());

        assertEquals(
                MatchType.CONTAINS,
                updated.matchType()
        );

        assertEquals(
                "123456789",
                updated.mediaId()
        );

        assertEquals(
                "Here is the requested price.",
                updated.replyMessage()
        );

        assertFalse(updated.active());

        assertEquals(10, updated.priority());
    }


    @Test
    void shouldDisableAutomationRule() {

        var created = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        var updated = ruleService.setRuleActive(
                emailA,
                created.id(),
                false
        );

        assertFalse(updated.active());
    }


    @Test
    void shouldEnableAutomationRule() {

        var created = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        ruleService.setRuleActive(
                emailA,
                created.id(),
                false
        );

        var updated = ruleService.setRuleActive(
                emailA,
                created.id(),
                true
        );

        assertTrue(updated.active());
    }


    @Test
    void shouldDeleteAutomationRule() {

        var created = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        ruleService.deleteRule(
                emailA,
                created.id()
        );

        ruleRepository.flush();

        assertFalse(
                ruleRepository.existsById(created.id())
        );
    }


    @Test
    void shouldRejectCreatingRuleForAnotherCustomer() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA,
                        createRequest(accountIdB)
                )
        );
    }


    @Test
    void shouldRejectReadingAnotherCustomerRule() {

        var rule = ruleService.createRule(
                emailB,
                createRequest(accountIdB)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.getRule(
                        emailA,
                        rule.id()
                )
        );
    }


    @Test
    void shouldRejectListingAnotherCustomerAccountRules() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.getAccountRules(
                        emailA,
                        accountIdB
                )
        );
    }


    @Test
    void shouldRejectUpdatingAnotherCustomerRule() {

        var rule = ruleService.createRule(
                emailB,
                createRequest(accountIdB)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.updateRule(
                        emailA,
                        rule.id(),
                        updateRequest()
                )
        );
    }


    @Test
    void shouldRejectDisablingAnotherCustomerRule() {

        var rule = ruleService.createRule(
                emailB,
                createRequest(accountIdB)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.setRuleActive(
                        emailA,
                        rule.id(),
                        false
                )
        );
    }


    @Test
    void shouldRejectDeletingAnotherCustomerRule() {

        var rule = ruleService.createRule(
                emailB,
                createRequest(accountIdB)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.deleteRule(
                        emailA,
                        rule.id()
                )
        );
    }


    @Test
    void shouldRejectBlankName() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "   ",
                "LINK",
                MatchType.EXACT,
                null,
                "Thank you!",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA, request
                )
        );
    }


    @Test
    void shouldRejectBlankKeyword() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Test Rule",
                "   ",
                MatchType.EXACT,
                null,
                "Thank you!",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA, request
                )
        );
    }


    @Test
    void shouldRejectBlankReplyMessage() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Test Rule",
                "LINK",
                MatchType.EXACT,
                null,
                "   ",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA, request
                )
        );
    }


    @Test
    void shouldRejectNegativePriority() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Test Rule",
                "LINK",
                MatchType.EXACT,
                null,
                "Thank you!",
                true,
                -1
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA, request
                )
        );
    }


    @Test
    void shouldRejectInvalidMediaId() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Test Rule",
                "LINK",
                MatchType.EXACT,
                "invalid-media-id",
                "Thank you!",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA, request
                )
        );
    }


    @Test
    void shouldRejectOversizedReplyMessage() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Test Rule",
                "LINK",
                MatchType.EXACT,
                null,
                "A".repeat(1001),
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA, request
                )
        );
    }


    @Test
    void shouldRejectOversizedKeyword() {

        var request = new CreateAutomationRuleRequest(
                accountIdA,
                "Test Rule",
                "A".repeat(256),
                MatchType.EXACT,
                null,
                "Thank you!",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(
                        emailA, request
                )
        );
    }


    @Test
    void shouldRejectIncompleteUpdateRequest() {

        var created = ruleService.createRule(
                emailA,
                createRequest(accountIdA)
        );

        var request = new UpdateAutomationRuleRequest(
                "Updated Rule",
                "LINK",
                null,
                null,
                "Thank you!",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.updateRule(
                        emailA,
                        created.id(),
                        request
                )
        );
    }

    @Test
    void shouldCreateAndUpdateMultiKeywordRule() {

        var createMulti = new CreateAutomationRuleRequest(
                accountIdA,
                "Multi Keyword Rule",
                null,
                null,
                List.of(
                        new AutomationKeywordRequest("LINK", MatchType.EXACT),
                        new AutomationKeywordRequest("PRICE", MatchType.CONTAINS),
                        new AutomationKeywordRequest("GUIDE", null)
                ),
                null,
                "Here are the details!",
                true,
                10
        );

        var created = ruleService.createRule(emailA, createMulti);

        assertEquals(3, created.keywords().size());
        assertEquals("LINK", created.keyword());
        assertEquals(MatchType.EXACT, created.matchType());
        assertEquals(MatchType.EXACT, created.keywords().get(2).matchType());

        var updateMulti = new UpdateAutomationRuleRequest(
                "Updated Multi Keyword Rule",
                null,
                null,
                List.of(
                        new AutomationKeywordRequest("LINK", MatchType.EXACT),
                        new AutomationKeywordRequest("INFO", MatchType.CONTAINS)
                ),
                null,
                "Updated details!",
                true,
                20
        );

        var updated = ruleService.updateRule(emailA, created.id(), updateMulti);

        assertEquals(2, updated.keywords().size());
        assertEquals("LINK", updated.keywords().get(0).keyword());
        assertEquals("INFO", updated.keywords().get(1).keyword());
        assertEquals(MatchType.CONTAINS, updated.keywords().get(1).matchType());
    }

    @Test
    void shouldRejectEmptyAndDuplicateKeywordLists() {

        var emptyListRequest = new CreateAutomationRuleRequest(
                accountIdA,
                "Empty Keywords",
                null,
                null,
                List.of(),
                null,
                "Thank you!",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(emailA, emptyListRequest)
        );

        var duplicateListRequest = new CreateAutomationRuleRequest(
                accountIdA,
                "Duplicate Keywords",
                null,
                null,
                List.of(
                        new AutomationKeywordRequest("LINK", MatchType.EXACT),
                        new AutomationKeywordRequest(" link ", MatchType.EXACT)
                ),
                null,
                "Thank you!",
                true,
                100
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.createRule(emailA, duplicateListRequest)
        );
    }

    @Test
    void shouldCreateAndUpdateMultiVariantRuleAndValidateActiveVariants() {

        var createVariants = new CreateAutomationRuleRequest(
                accountIdA,
                "Multi Variant Rule",
                "LINK",
                MatchType.EXACT,
                null,
                null,
                null,
                List.of(
                        new AutomationReplyVariantRequest("First reply", 2, 0, true),
                        new AutomationReplyVariantRequest("Second reply", 1, 1, true)
                ),
                true,
                10
        );

        var created = ruleService.createRule(emailA, createVariants);

        assertEquals(2, created.replyVariants().size());
        assertEquals("First reply", created.replyMessage());
        assertEquals(2, created.replyVariants().get(0).weight());

        var inactiveRuleWithDisabledVariant = ruleService.createRule(
                emailA,
                new CreateAutomationRuleRequest(
                        accountIdA,
                        "Paused Rule",
                        "PRICE",
                        MatchType.EXACT,
                        null,
                        null,
                        null,
                        List.of(new AutomationReplyVariantRequest("Paused reply", 1, 0, false)),
                        false,
                        20
                )
        );

        assertFalse(inactiveRuleWithDisabledVariant.active());
        assertThrows(
                IllegalArgumentException.class,
                () -> ruleService.setRuleActive(emailA, inactiveRuleWithDisabledVariant.id(), true)
        );
    }

    @Test
    void shouldCreateUpdateAndRemoveDmCardOnAutomationRule() {

        var createCardRule = new CreateAutomationRuleRequest(
                accountIdA,
                "Card Only Rule",
                null,
                null,
                List.of(new AutomationKeywordRequest("GUIDE", MatchType.EXACT)),
                null,
                null,
                null,
                new DmCardRequest(
                        DmCardTemplateType.GENERIC,
                        "Free Creator Guide",
                        "Tap below to access",
                        "https://cdn.example.com/guide.png",
                        "https://example.com/guide",
                        true,
                        List.of(new DmCardButtonRequest(
                                DmCardButtonType.WEB_URL,
                                "Open Guide",
                                "https://example.com/guide",
                                null,
                                0
                        ))
                ),
                true,
                10
        );

        var created = ruleService.createRule(emailA, createCardRule);

        assertNotNull(created.dmCard());
        assertEquals("Free Creator Guide", created.dmCard().title());
        assertEquals(1, created.dmCard().buttons().size());
        assertEquals("Free Creator Guide", created.replyMessage());
        assertTrue(created.replyVariants().isEmpty());

        var updateToButtonCard = new UpdateAutomationRuleRequest(
                "Updated Button Card Rule",
                null,
                null,
                List.of(new AutomationKeywordRequest("GUIDE", MatchType.EXACT)),
                null,
                "Fallback text",
                null,
                new DmCardRequest(
                        DmCardTemplateType.BUTTON,
                        "Choose an option",
                        null,
                        null,
                        null,
                        true,
                        List.of(new DmCardButtonRequest(
                                DmCardButtonType.POSTBACK,
                                "Get Started",
                                null,
                                "START",
                                0
                        ))
                ),
                true,
                20
        );

        var updated = ruleService.updateRule(emailA, created.id(), updateToButtonCard);

        assertNotNull(updated.dmCard());
        assertEquals(DmCardTemplateType.BUTTON, updated.dmCard().templateType());
        assertEquals(DmCardButtonType.POSTBACK, updated.dmCard().buttons().get(0).buttonType());
        assertEquals(1, updated.replyVariants().size());
    }
}
