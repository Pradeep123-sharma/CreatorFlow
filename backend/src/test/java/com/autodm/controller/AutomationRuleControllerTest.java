package com.autodm.controller;

import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.entity.User;
import com.autodm.enums.MatchType;

import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.UserRepository;

import com.autodm.service.AutomationRuleService;
import com.autodm.service.InstagramAccountService;

import jakarta.servlet.Filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AutomationRuleControllerTest {

    private static final String BASE_URL =
            "/api/automation/rules";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private InstagramAccountRepository accountRepository;

    @Autowired
    private AutomationRuleRepository ruleRepository;

    @Autowired
    private InstagramAccountService accountService;

    @Autowired
    private AutomationRuleService ruleService;

    @Autowired
    private com.autodm.repository.SubscriptionPlanRepository planRepository;

    @Autowired
    private com.autodm.repository.PlanEntitlementRepository entitlementRepository;

    @Autowired
    private com.autodm.service.SubscriptionService subscriptionService;

    private MockMvc mockMvc;

    private String emailA;
    private String emailB;

    private Long accountIdA;
    private Long accountIdB;


    @BeforeEach
    void setUp() throws SQLException {
        com.autodm.TestDatabaseGuard.assertTestDatabase(dataSource);

        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        emailA = "automation-a-" + UUID.randomUUID()
                + "@example.com";

        emailB = "automation-b-" + UUID.randomUUID()
                + "@example.com";

        accountIdA = createAccount(
                emailA, "automation_customer_a"
        );

        accountIdB = createAccount(
                emailB, "automation_customer_b"
        );
    }


    private Long createAccount(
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


    private String createJson(Long accountId) {

        return """
                {
                    "instagramAccountId": %d,
                    "name": "Product Link Automation",
                    "keyword": "LINK",
                    "matchType": "EXACT",
                    "mediaId": null,
                    "replyMessage": "Thanks for your interest!",
                    "active": true,
                    "priority": 100
                }
                """.formatted(accountId);
    }


    private String updateJson() {

        return """
                {
                    "name": "Updated Automation",
                    "keyword": "PRICE",
                    "matchType": "CONTAINS",
                    "mediaId": "123456789",
                    "replyMessage": "Here is the requested price.",
                    "active": false,
                    "priority": 10
                }
                """;
    }


    private Long createRule(
            String email,
            Long accountId
    ) {

        return ruleService.createRule(
                email,
                new CreateAutomationRuleRequest(
                        accountId,
                        "Test Automation",
                        "LINK",
                        MatchType.EXACT,
                        null,
                        "Thank you!",
                        true,
                        100
                )
        ).id();
    }


    @Test
    void shouldRejectUnauthenticatedGetRequest()
            throws Exception {

        mockMvc.perform(
                        get(BASE_URL)
                )
                .andExpect(status().is3xxRedirection());
    }


    @Test
    void shouldRejectUnauthenticatedCreateRequest()
            throws Exception {

        mockMvc.perform(
                        post(BASE_URL)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createJson(accountIdA))
                )
                .andExpect(status().is3xxRedirection());

        assertEquals(
                0L,
                ruleRepository.countByInstagramAccount_Id(
                        accountIdA
                )
        );
    }


    @Test
    void shouldRejectCreateWithoutCsrf()
            throws Exception {

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createJson(accountIdA))
                )
                .andExpect(status().isForbidden());
    }


    @Test
    void shouldRejectUpdateWithoutCsrf()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        put(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateJson())
                )
                .andExpect(status().isForbidden());
    }


    @Test
    void shouldRejectPatchWithoutCsrf()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        patch(BASE_URL + "/" + ruleId + "/active")
                                .with(user(emailA))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                {"active": false}
                                """)
                )
                .andExpect(status().isForbidden());
    }


    @Test
    void shouldRejectDeleteWithoutCsrf()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        delete(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                )
                .andExpect(status().isForbidden());

        assertTrue(ruleRepository.existsById(ruleId));
    }


    @Test
    void shouldCreateAutomationRule()
            throws Exception {

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createJson(accountIdA))
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name")
                        .value("Product Link Automation"))
                .andExpect(jsonPath("$.keyword").value("LINK"))
                .andExpect(jsonPath("$.matchType").value("EXACT"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.priority").value(100))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.encryptedAccessToken")
                        .doesNotExist());

        assertEquals(
                1L,
                ruleRepository.countByInstagramAccount_Id(
                        accountIdA
                )
        );
    }


    @Test
    void shouldListOnlyOwnedRules()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        createRule(emailB, accountIdB);

        mockMvc.perform(
                        get(BASE_URL)
                                .with(user(emailA))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id")
                        .value(ruleId.intValue()));
    }


    @Test
    void shouldGetSingleOwnedRule()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        get(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(ruleId.intValue()))
                .andExpect(jsonPath("$.keyword").value("LINK"));
    }


    @Test
    void shouldGetAccountSpecificRules()
            throws Exception {

        createRule(emailA, accountIdA);

        createRule(emailB, accountIdB);

        mockMvc.perform(
                        get(BASE_URL + "/account/" + accountIdA)
                                .with(user(emailA))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].instagramAccountId")
                        .value(accountIdA.intValue()));
    }


    @Test
    void shouldUpdateOwnedRule()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        put(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateJson())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name")
                        .value("Updated Automation"))
                .andExpect(jsonPath("$.keyword").value("PRICE"))
                .andExpect(jsonPath("$.matchType")
                        .value("CONTAINS"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.priority").value(10));
    }


    @Test
    void shouldDisableOwnedRule()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        patch(BASE_URL + "/" + ruleId + "/active")
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                {"active": false}
                                """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        assertFalse(
                ruleRepository.findById(ruleId)
                        .orElseThrow()
                        .isActive()
        );
    }


    @Test
    void shouldEnableOwnedRule()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        ruleService.setRuleActive(
                emailA, ruleId, false
        );

        mockMvc.perform(
                        patch(BASE_URL + "/" + ruleId + "/active")
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                {"active": true}
                                """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }


    @Test
    void shouldDeleteOwnedRule()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        delete(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .with(csrf())
                )
                .andExpect(status().isNoContent());

        ruleRepository.flush();

        assertFalse(ruleRepository.existsById(ruleId));
    }


    @Test
    void shouldRejectCreatingRuleForAnotherCustomer()
            throws Exception {

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createJson(accountIdB))
                )
                .andExpect(status().isNotFound());

        assertEquals(
                0L,
                ruleRepository.countByInstagramAccount_Id(
                        accountIdB
                )
        );
    }


    @Test
    void shouldRejectReadingAnotherCustomerRule()
            throws Exception {

        Long ruleId = createRule(emailB, accountIdB);

        mockMvc.perform(
                        get(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                )
                .andExpect(status().isNotFound());
    }


    @Test
    void shouldRejectListingAnotherCustomerAccountRules()
            throws Exception {

        mockMvc.perform(
                        get(BASE_URL + "/account/" + accountIdB)
                                .with(user(emailA))
                )
                .andExpect(status().isNotFound());
    }


    @Test
    void shouldRejectUpdatingAnotherCustomerRule()
            throws Exception {

        Long ruleId = createRule(emailB, accountIdB);

        mockMvc.perform(
                        put(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateJson())
                )
                .andExpect(status().isNotFound());

        assertEquals(
                "LINK",
                ruleRepository.findById(ruleId)
                        .orElseThrow()
                        .getKeywords()
                        .get(0)
                        .getKeyword()
        );
    }


    @Test
    void shouldRejectDisablingAnotherCustomerRule()
            throws Exception {

        Long ruleId = createRule(emailB, accountIdB);

        mockMvc.perform(
                        patch(BASE_URL + "/" + ruleId + "/active")
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                {"active": false}
                                """)
                )
                .andExpect(status().isNotFound());

        assertTrue(
                ruleRepository.findById(ruleId)
                        .orElseThrow()
                        .isActive()
        );
    }


    @Test
    void shouldRejectDeletingAnotherCustomerRule()
            throws Exception {

        Long ruleId = createRule(emailB, accountIdB);

        mockMvc.perform(
                        delete(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .with(csrf())
                )
                .andExpect(status().isNotFound());

        assertTrue(ruleRepository.existsById(ruleId));
    }


    @Test
    void shouldRejectBlankKeyword()
            throws Exception {

        String json = createJson(accountIdA)
                .replace(
                        "\"keyword\": \"LINK\"",
                        "\"keyword\": \"   \""
                );

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Keyword is required"));
    }


    @Test
    void shouldRejectNegativePriority()
            throws Exception {

        String json = createJson(accountIdA)
                .replace(
                        "\"priority\": 100",
                        "\"priority\": -1"
                );

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest());
    }


    @Test
    void shouldRejectInvalidMatchType()
            throws Exception {

        String json = createJson(accountIdA)
                .replace(
                        "\"matchType\": \"EXACT\"",
                        "\"matchType\": \"INVALID\""
                );

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest());
    }


    @Test
    void shouldRejectMissingActiveStatus()
            throws Exception {

        Long ruleId = createRule(emailA, accountIdA);

        mockMvc.perform(
                        patch(BASE_URL + "/" + ruleId + "/active")
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Active status is required"));
    }


    @Test
    void shouldRejectMalformedJson()
            throws Exception {

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{invalid-json")
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldCreateAndUpdateRuleWithMultipleKeywords()
            throws Exception {

        String createMultiJson = """
                {
                    "instagramAccountId": %d,
                    "name": "Multi Keyword Automation",
                    "keywords": [
                        {"keyword": "LINK", "matchType": "EXACT"},
                        {"keyword": "PRICE", "matchType": "CONTAINS"}
                    ],
                    "mediaId": null,
                    "replyMessage": "Thanks for your interest!",
                    "active": true,
                    "priority": 100
                }
                """.formatted(accountIdA);

        var result = mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createMultiJson)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.keyword").value("LINK"))
                .andExpect(jsonPath("$.matchType").value("EXACT"))
                .andExpect(jsonPath("$.keywords.length()").value(2))
                .andExpect(jsonPath("$.keywords[0].keyword").value("LINK"))
                .andExpect(jsonPath("$.keywords[1].keyword").value("PRICE"))
                .andExpect(jsonPath("$.keywords[1].matchType").value("CONTAINS"))
                .andReturn();

        Long ruleId = Long.valueOf(
                com.jayway.jsonpath.JsonPath.read(
                        result.getResponse().getContentAsString(),
                        "$.id"
                ).toString()
        );

        String updateMultiJson = """
                {
                    "name": "Multi Keyword Automation",
                    "keywords": [
                        {"keyword": "LINK", "matchType": "EXACT"},
                        {"keyword": "GUIDE", "matchType": "CONTAINS"}
                    ],
                    "mediaId": null,
                    "replyMessage": "Updated reply!",
                    "active": true,
                    "priority": 50
                }
                """;

        mockMvc.perform(
                        put(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateMultiJson)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keywords.length()").value(2))
                .andExpect(jsonPath("$.keywords[0].keyword").value("LINK"))
                .andExpect(jsonPath("$.keywords[1].keyword").value("GUIDE"));
    }

    @Test
    void shouldRejectDuplicateKeywordsInRequest()
            throws Exception {

        String duplicateJson = """
                {
                    "instagramAccountId": %d,
                    "name": "Duplicate Keyword Rule",
                    "keywords": [
                        {"keyword": "LINK", "matchType": "EXACT"},
                        {"keyword": "link", "matchType": "EXACT"}
                    ],
                    "replyMessage": "Thanks!",
                    "active": true,
                    "priority": 100
                }
                """.formatted(accountIdA);

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(duplicateJson)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Duplicate keyword is not allowed"));
    }

    @Test
    void shouldCreateAndUpdateRuleWithMultipleReplyVariants()
            throws Exception {

        String createVariantsJson = """
                {
                    "instagramAccountId": %d,
                    "name": "Multi Variant Automation",
                    "keywords": [
                        {"keyword": "LINK", "matchType": "EXACT"}
                    ],
                    "replyVariants": [
                        {"replyMessage": "Variant one reply!", "weight": 2, "position": 0, "active": true},
                        {"replyMessage": "Variant two reply!", "weight": 1, "position": 1, "active": true}
                    ],
                    "active": true,
                    "priority": 100
                }
                """.formatted(accountIdA);

        var result = mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createVariantsJson)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replyMessage").value("Variant one reply!"))
                .andExpect(jsonPath("$.replyVariants.length()").value(2))
                .andExpect(jsonPath("$.replyVariants[0].weight").value(2))
                .andExpect(jsonPath("$.replyVariants[1].replyMessage").value("Variant two reply!"))
                .andReturn();

        Long ruleId = Long.valueOf(
                com.jayway.jsonpath.JsonPath.read(
                        result.getResponse().getContentAsString(),
                        "$.id"
                ).toString()
        );

        String updateVariantsJson = """
                {
                    "name": "Multi Variant Automation",
                    "keywords": [
                        {"keyword": "LINK", "matchType": "EXACT"}
                    ],
                    "replyVariants": [
                        {"replyMessage": "Disabled first", "weight": 1, "position": 0, "active": false},
                        {"replyMessage": "Updated active reply!", "weight": 3, "position": 1, "active": true}
                    ],
                    "active": true,
                    "priority": 50
                }
                """;

        mockMvc.perform(
                        put(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateVariantsJson)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replyMessage").value("Updated active reply!"))
                .andExpect(jsonPath("$.replyVariants.length()").value(2))
                .andExpect(jsonPath("$.replyVariants[0].active").value(false))
                .andExpect(jsonPath("$.replyVariants[1].weight").value(3));
    }

    @Test
    void shouldRejectActiveRuleWithoutActiveReplyVariants()
            throws Exception {

        String invalidVariantsJson = """
                {
                    "instagramAccountId": %d,
                    "name": "No Active Variant Rule",
                    "keyword": "LINK",
                    "matchType": "EXACT",
                    "replyVariants": [
                        {"replyMessage": "Disabled reply", "weight": 1, "position": 0, "active": false}
                    ],
                    "active": true,
                    "priority": 100
                }
                """.formatted(accountIdA);

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidVariantsJson)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("At least one active reply variant is required when rule is active"));
    }

    @Test
    void shouldCreateAndUpdateRuleWithDmCardAndRejectInvalidCardUrl()
            throws Exception {

        String createCardJson = """
                {
                    "instagramAccountId": %d,
                    "name": "DM Card Rule",
                    "keywords": [
                        {"keyword": "GUIDE", "matchType": "EXACT"}
                    ],
                    "dmCard": {
                        "templateType": "GENERIC",
                        "title": "Creator Starter Kit",
                        "subtitle": "Free PDF inside",
                        "imageUrl": "https://cdn.example.com/kit.png",
                        "defaultActionUrl": "https://example.com/kit",
                        "active": true,
                        "buttons": [
                            {"buttonType": "WEB_URL", "title": "Download", "url": "https://example.com/kit", "position": 0}
                        ]
                    },
                    "active": true,
                    "priority": 100
                }
                """.formatted(accountIdA);

        var result = mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createCardJson)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replyMessage").value("Creator Starter Kit"))
                .andExpect(jsonPath("$.dmCard.templateType").value("GENERIC"))
                .andExpect(jsonPath("$.dmCard.buttons.length()").value(1))
                .andExpect(jsonPath("$.dmCard.buttons[0].url").value("https://example.com/kit"))
                .andReturn();

        Long ruleId = Long.valueOf(
                com.jayway.jsonpath.JsonPath.read(
                        result.getResponse().getContentAsString(),
                        "$.id"
                ).toString()
        );

        String invalidUrlJson = """
                {
                    "name": "DM Card Rule",
                    "keywords": [
                        {"keyword": "GUIDE", "matchType": "EXACT"}
                    ],
                    "dmCard": {
                        "templateType": "BUTTON",
                        "title": "Click below",
                        "active": true,
                        "buttons": [
                            {"buttonType": "WEB_URL", "title": "Bad", "url": "javascript:alert(1)", "position": 0}
                        ]
                    },
                    "active": true,
                    "priority": 100
                }
                """;

        mockMvc.perform(
                        put(BASE_URL + "/" + ruleId)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidUrlJson)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("DM card button URL is invalid"));
    }

    @Test
    void playbookTemplatesRespectEntitlementsAndCreateRulesWhenAllowed() throws Exception {
        String linkPlaybookJson = """
                {
                    "instagramAccountId": %d,
                    "name": "Send Links in DMs (LINK)",
                    "keyword": "LINK",
                    "matchType": "CONTAINS",
                    "keywords": [
                        {"keyword": "LINK", "matchType": "CONTAINS"}
                    ],
                    "replyMessage": "Hey! Here is the link you asked for.",
                    "replyVariants": [
                        {"replyMessage": "Hey! Here is the link you asked for.", "weight": 1, "position": 0, "active": true}
                    ],
                    "publicReplies": [
                        {"replyMessage": "Sent! Check your DMs", "position": 0, "active": true}
                    ],
                    "dmCard": {
                        "templateType": "GENERIC",
                        "title": "Your Requested Link",
                        "subtitle": "Tap below to open your link",
                        "active": true,
                        "buttons": [
                            {"buttonType": "WEB_URL", "title": "Open Link", "url": "https://example.com/gear", "position": 0}
                        ]
                    },
                    "active": true,
                    "priority": 1
                }
                """.formatted(accountIdA);

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(linkPlaybookJson)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.keyword").value("LINK"))
                .andExpect(jsonPath("$.publicReplies.length()").value(1))
                .andExpect(jsonPath("$.dmCard.buttons[0].url").value("https://example.com/gear"));

        String pricePlaybookJson = """
                {
                    "instagramAccountId": %d,
                    "name": "Answer Keyword Questions (PRICE)",
                    "keyword": "PRICE",
                    "matchType": "CONTAINS",
                    "keywords": [
                        {"keyword": "PRICE", "matchType": "CONTAINS"}
                    ],
                    "replyMessage": "Thanks for reaching out! Here are our current packages.",
                    "replyVariants": [
                        {"replyMessage": "Thanks for reaching out! Here are our current packages.", "weight": 1, "position": 0, "active": true}
                    ],
                    "publicReplies": [
                        {"replyMessage": "Just sent you the details in DMs", "position": 0, "active": true}
                    ],
                    "active": true,
                    "priority": 2
                }
                """.formatted(accountIdA);

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailA))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(pricePlaybookJson)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.keyword").value("PRICE"))
                .andExpect(jsonPath("$.replyMessage").value("Thanks for reaching out! Here are our current packages."));

        // User without an active subscription must be blocked by entitlement checks (403 Forbidden)
        String emailNoPlan = "no-plan-" + UUID.randomUUID() + "@example.com";
        User noPlanUser = User.builder()
                .email(emailNoPlan)
                .passwordHash("dummy-test-password-hash")
                .build();
        userRepository.saveAndFlush(noPlanUser);
        String noPlanIgUserId = "ig-" + UUID.randomUUID();
        accountService.saveAccount(
                emailNoPlan,
                noPlanIgUserId,
                "no_plan_creator",
                "dummy-test-access-token",
                null
        );
        accountRepository.flush();
        Long noPlanAccountId = accountRepository.findByIgUserId(noPlanIgUserId).orElseThrow().getId();

        String noPlanPlaybookJson = """
                {
                    "instagramAccountId": %d,
                    "name": "Share a Resource (GUIDE)",
                    "keyword": "GUIDE",
                    "matchType": "CONTAINS",
                    "keywords": [
                        {"keyword": "GUIDE", "matchType": "CONTAINS"}
                    ],
                    "replyMessage": "Here is your guide.",
                    "active": true,
                    "priority": 1
                }
                """.formatted(noPlanAccountId);

        mockMvc.perform(
                        post(BASE_URL)
                                .with(user(emailNoPlan))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(noPlanPlaybookJson)
                )
                .andExpect(status().isForbidden());
    }
}
