package com.autodm.controller;

import com.autodm.entity.User;
import com.autodm.entity.UserRole;
import com.autodm.enums.QuotaReservationOutcome;
import com.autodm.repository.AdminAuditLogRepository;
import com.autodm.repository.UserRepository;
import com.autodm.service.SubscriptionService;
import com.autodm.service.UsageQuotaService;
import jakarta.servlet.Filter;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SubscriptionPlanApiIntegrationTest {

    private static final String PASSWORD = "IntegrationPassword123!";
    private static final String REQUIRED_ENTITLEMENTS = """
            {
              "entitlements": [
                {"key":"monthly_dm","type":"INTEGER","numericValue":50},
                {"key":"instagram_accounts","type":"INTEGER","numericValue":2},
                {"key":"automation_rules","type":"INTEGER","numericValue":3},
                {"key":"keyword_matching","type":"BOOLEAN","booleanValue":true},
                {"key":"media_targeting","type":"BOOLEAN","booleanValue":true},
                {"key":"follow_gate","type":"BOOLEAN","booleanValue":false},
                {"key":"reply_variants","type":"BOOLEAN","booleanValue":true},
                {"key":"public_replies","type":"BOOLEAN","booleanValue":true},
                {"key":"dm_cards","type":"BOOLEAN","booleanValue":false}
              ]
            }
            """;
    private static final AtomicLong EVENT_IDS = new AtomicLong(System.currentTimeMillis() * 1_000L);

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminAuditLogRepository auditLogRepository;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private UsageQuotaService usageQuotaService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void requireTestDatabase() throws SQLException {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
        com.autodm.TestDatabaseGuard.assertTestDatabase(dataSource);
    }

    @Test
    void adminCanCreateRetrieveConfigurePublishAndUnpublishWithAuditPersistence() throws Exception {
        User admin = createUser(UserRole.ADMIN);
        MockHttpSession adminSession = login(admin);
        String planName = uniquePlanName();

        long planId = createDraft(adminSession, planName);

        mockMvc.perform(get("/api/admin/plans/{planId}", planId)
                        .session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(planName))
                .andExpect(jsonPath("$.published").value(false))
                .andExpect(jsonPath("$.entitlements").isEmpty());

        configureEntitlements(adminSession, planId);

        MvcResult configuredPlan = mockMvc.perform(get("/api/admin/plans/{planId}", planId)
                        .session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entitlements.length()").value(9))
                .andReturn();
        Set<String> entitlementKeys = new HashSet<>();
        List<String> keysFromApi = com.jayway.jsonpath.JsonPath.read(
                configuredPlan.getResponse().getContentAsString(),
                "$.entitlements[*].key"
        );
        entitlementKeys.addAll(keysFromApi);
        assertEquals(
                Set.of(
                        "monthly_dm",
                        "instagram_accounts",
                        "automation_rules",
                        "keyword_matching",
                        "media_targeting",
                        "follow_gate",
                        "reply_variants",
                        "public_replies",
                        "dm_cards"
                ),
                entitlementKeys
        );

        mockMvc.perform(post("/api/admin/plans/{planId}/publish", planId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true));

        MvcResult publicCatalog = mockMvc.perform(get("/api/plans"))
                .andExpect(status().isOk())
                .andReturn();
        List<String> publicPlanNames = com.jayway.jsonpath.JsonPath.read(
                publicCatalog.getResponse().getContentAsString(),
                "$[*].name"
        );
        assertTrue(publicPlanNames.contains(planName));

        mockMvc.perform(post("/api/admin/plans/{planId}/unpublish", planId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(false));

        MvcResult unpublishedCatalog = mockMvc.perform(get("/api/plans"))
                .andExpect(status().isOk())
                .andReturn();
        List<String> unpublishedPlanNames = com.jayway.jsonpath.JsonPath.read(
                unpublishedCatalog.getResponse().getContentAsString(),
                "$[*].name"
        );
        assertFalse(unpublishedPlanNames.contains(planName));

        auditLogRepository.flush();
        List<String> recordedActions = jdbcTemplate.queryForList(
                "SELECT action FROM admin_audit_logs WHERE admin_email = ? AND target_id = ? ORDER BY id",
                String.class,
                admin.getEmail(),
                Long.toString(planId)
        );
        assertEquals(
                List.of(
                        "CREATE_SUBSCRIPTION_PLAN",
                        "UPDATE_PLAN_ENTITLEMENTS",
                        "PUBLISH_SUBSCRIPTION_PLAN",
                        "UNPUBLISH_SUBSCRIPTION_PLAN"
                ),
                recordedActions
        );
    }

    @Test
    void subscriptionAndUsageReadsUsePrincipalAndRetainTheAssignedTerms() throws Exception {
        User admin = createUser(UserRole.ADMIN);
        MockHttpSession adminSession = login(admin);
        User subscriber = createUser(UserRole.USER);
        MockHttpSession subscriberSession = login(subscriber);
        User otherUser = createUser(UserRole.USER);
        MockHttpSession otherSession = login(otherUser);

        long planId = createDraft(adminSession, uniquePlanName());
        configureEntitlements(adminSession, planId);
        publish(adminSession, planId);

        subscriptionService.assignPublishedPlan(subscriber.getId(), planId);
        assertTrue(subscriptionService.getCurrentActiveSubscription(subscriber.getId()).isPresent());

        long eventId = EVENT_IDS.incrementAndGet();
        long deliveryId = EVENT_IDS.incrementAndGet();
        assertEquals(
                QuotaReservationOutcome.RESERVED,
                usageQuotaService.reserve(subscriber.getId(), eventId, deliveryId, "monthly_dm")
        );

        mockMvc.perform(get("/api/subscriptions/me")
                        .session(subscriberSession)
                        .param("userId", otherUser.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.subscription.priceMinor").value(1299))
                .andExpect(jsonPath("$.subscription.currency").value("USD"))
                .andExpect(jsonPath("$.subscription.billingInterval").value("MONTH"))
                .andExpect(jsonPath("$.subscription.billingIntervalCount").value(1));

        mockMvc.perform(get("/api/subscriptions/me/usage")
                        .session(subscriberSession)
                        .param("userId", otherUser.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.limit").value(50))
                .andExpect(jsonPath("$.used").value(0))
                .andExpect(jsonPath("$.reserved").value(1))
                .andExpect(jsonPath("$.remaining").value(49));

        mockMvc.perform(get("/api/subscriptions/me")
                        .session(otherSession)
                        .param("userId", subscriber.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NO_ACTIVE_SUBSCRIPTION"))
                .andExpect(jsonPath("$.subscription").value(nullValue()));

        mockMvc.perform(get("/api/subscriptions/me/usage")
                        .session(otherSession)
                        .param("userId", subscriber.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NO_ACTIVE_SUBSCRIPTION"))
                .andExpect(jsonPath("$.limit").value(nullValue()));

        mockMvc.perform(post("/api/admin/plans/{planId}/unpublish", planId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/plans/{planId}", planId)
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest(uniquePlanName(), 9876, "EUR", "YEAR", 2)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/subscriptions/me")
                        .session(subscriberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.priceMinor").value(1299))
                .andExpect(jsonPath("$.subscription.currency").value("USD"))
                .andExpect(jsonPath("$.subscription.billingInterval").value("MONTH"))
                .andExpect(jsonPath("$.subscription.billingIntervalCount").value(1));
    }

    @Test
    void rejectsUnauthorizedSuspendedAndCsrfRequestsAndProtectsReferencedPlans() throws Exception {
        mockMvc.perform(get("/api/admin/plans")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        User admin = createUser(UserRole.ADMIN);
        MockHttpSession adminSession = login(admin);
        User regularUser = createUser(UserRole.USER);
        MockHttpSession regularSession = login(regularUser);

        mockMvc.perform(get("/api/admin/plans")
                        .session(regularSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/plans")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest(uniquePlanName(), 0, "USD", "MONTH", 1)))
                .andExpect(status().isForbidden());

        long planId = createDraft(adminSession, uniquePlanName());
        configureEntitlements(adminSession, planId);
        publish(adminSession, planId);
        subscriptionService.assignPublishedPlan(regularUser.getId(), planId);

        mockMvc.perform(post("/api/admin/plans/{planId}/unpublish", planId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/admin/plans/{planId}/entitlements", planId)
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUIRED_ENTITLEMENTS))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/admin/plans/{planId}", planId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isConflict());

        jdbcTemplate.update(
                "UPDATE users SET suspended = TRUE, suspended_at = CURRENT_TIMESTAMP WHERE id = ?",
                admin.getId()
        );
        entityManager.clear();

        mockMvc.perform(get("/api/admin/plans")
                        .session(adminSession))
                .andExpect(status().isForbidden());
    }

    private User createUser(UserRole role) {
        return userRepository.saveAndFlush(User.builder()
                .email("subscription-api-" + UUID.randomUUID() + "@example.com")
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .emailVerified(true)
                .role(role)
                .build());
    }

    private MockHttpSession login(User user) throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .accept(MediaType.APPLICATION_JSON)
                        .param("username", user.getEmail())
                        .param("password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    @Test
    void publishedPlansAreOrderedByPriceAscendingWithIdTieBreaker() throws Exception {
        User admin = createUser(UserRole.ADMIN);
        MockHttpSession adminSession = login(admin);

        long expensiveId = createDraftWithPrice(adminSession, "Alpha-" + UUID.randomUUID(), 99900);
        long firstMidId = createDraftWithPrice(adminSession, "Zebra-" + UUID.randomUUID(), 49900);
        long secondMidId = createDraftWithPrice(adminSession, "Beta-" + UUID.randomUUID(), 49900);
        long freeId = createDraftWithPrice(adminSession, "Mid-" + UUID.randomUUID(), 0);

        for (long id : new long[]{expensiveId, firstMidId, secondMidId, freeId}) {
            configureEntitlements(adminSession, id);
            publish(adminSession, id);
        }

        MvcResult result = mockMvc.perform(get("/api/plans"))
                .andExpect(status().isOk())
                .andReturn();

        List<Number> ids = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$[*].id");
        List<Long> actualOrder = ids.stream()
                .map(Number::longValue)
                .filter(id -> id == expensiveId || id == firstMidId || id == secondMidId || id == freeId)
                .toList();

        assertEquals(List.of(freeId, firstMidId, secondMidId, expensiveId), actualOrder);
    }

    private long createDraftWithPrice(MockHttpSession adminSession, String name, long priceMinor) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/plans")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest(name, priceMinor, "INR", "MONTH", 1)))
                .andExpect(status().isCreated())
                .andReturn();
        return Long.parseLong(com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.id"
        ).toString());
    }

    private long createDraft(MockHttpSession adminSession, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/plans")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(planRequest(name, 1299, "USD", "MONTH", 1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.published").value(false))
                .andReturn();
        return Long.parseLong(com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.id"
        ).toString());
    }

    private void configureEntitlements(MockHttpSession adminSession, long planId) throws Exception {
        mockMvc.perform(put("/api/admin/plans/{planId}/entitlements", planId)
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUIRED_ENTITLEMENTS))
                .andExpect(status().isOk());
    }

    private void publish(MockHttpSession adminSession, long planId) throws Exception {
        mockMvc.perform(post("/api/admin/plans/{planId}/publish", planId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true));
    }

    private String planRequest(String name, long priceMinor, String currency, String interval, int count) {
        return """
                {
                  "name": "%s",
                  "description": "Integration test plan",
                  "priceMinor": %d,
                  "currency": "%s",
                  "billingInterval": "%s",
                  "billingIntervalCount": %d
                }
                """.formatted(name, priceMinor, currency, interval, count);
    }

    private String uniquePlanName() {
        return "subscription-api-" + UUID.randomUUID();
    }
}
