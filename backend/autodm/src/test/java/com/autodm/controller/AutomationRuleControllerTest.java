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

    private MockMvc mockMvc;

    private String emailA;
    private String emailB;

    private Long accountIdA;
    private Long accountIdB;


    @BeforeEach
    void setUp() throws SQLException {


        try (var connection = dataSource.getConnection()) {

            assertEquals(
                    "auto_dm_test",
                    connection.getCatalog(),
                    "Tests must run only on auto_dm_test"
            );
        }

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
}
