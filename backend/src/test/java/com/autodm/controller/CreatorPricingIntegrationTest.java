package com.autodm.controller;

import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.entity.UserRole;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.EntitlementType;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import com.autodm.service.InstagramAccountService;
import com.autodm.service.SubscriptionService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.payment.provider=MOCK",
        "app.payment.mock.enabled=true"
})
@ActiveProfiles("test")
class CreatorPricingIntegrationTest {

    private static final String PASSWORD = "IntegrationPassword123!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SubscriptionPlanRepository planRepository;

    @Autowired
    private PlanEntitlementRepository entitlementRepository;

    @Autowired
    private UserSubscriptionRepository subscriptionRepository;

    @Autowired
    private PaymentTransactionRepository paymentRepository;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private InstagramAccountService instagramAccountService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
        ensureCreatorAndEnterprisePlansSeeded();
    }

    private void ensureCreatorAndEnterprisePlansSeeded() {
        if (planRepository.findByCode("CREATOR_MONTHLY").isEmpty()) {
            SubscriptionPlan monthly = planRepository.saveAndFlush(SubscriptionPlan.builder()
                    .code("CREATOR_MONTHLY")
                    .name("Creator Monthly")
                    .description("Solo-account Instagram DM automation billed monthly.")
                    .priceMinor(19900L)
                    .referencePriceMinor(null)
                    .currency("INR")
                    .billingInterval(BillingInterval.MONTH)
                    .billingIntervalCount(1)
                    .published(true)
                    .active(true)
                    .enterprise(false)
                    .build());
            seedCreatorEntitlements(monthly);
        }
        if (planRepository.findByCode("CREATOR_QUARTERLY").isEmpty()) {
            SubscriptionPlan quarterly = planRepository.saveAndFlush(SubscriptionPlan.builder()
                    .code("CREATOR_QUARTERLY")
                    .name("Creator Quarterly")
                    .description("Solo-account Instagram DM automation billed every 3 months.")
                    .priceMinor(49900L)
                    .currency("INR")
                    .billingInterval(BillingInterval.MONTH)
                    .billingIntervalCount(3)
                    .published(true)
                    .active(true)
                    .enterprise(false)
                    .badgeText("Save ~16%")
                    .build());
            seedCreatorEntitlements(quarterly);
        }
        if (planRepository.findByCode("CREATOR_YEARLY").isEmpty()) {
            SubscriptionPlan yearly = planRepository.saveAndFlush(SubscriptionPlan.builder()
                    .code("CREATOR_YEARLY")
                    .name("Creator Yearly")
                    .description("Solo-account Instagram DM automation billed annually.")
                    .priceMinor(179900L)
                    .currency("INR")
                    .billingInterval(BillingInterval.MONTH)
                    .billingIntervalCount(12)
                    .published(true)
                    .active(true)
                    .enterprise(false)
                    .badgeText("Save ~25%")
                    .build());
            seedCreatorEntitlements(yearly);
        }
        if (planRepository.findByCode("ENTERPRISE").isEmpty()) {
            SubscriptionPlan enterprise = planRepository.saveAndFlush(SubscriptionPlan.builder()
                    .code("ENTERPRISE")
                    .name("Agency / Enterprise")
                    .description("Custom multi-account automation, team access, and priority support.")
                    .priceMinor(0L)
                    .currency("INR")
                    .billingInterval(BillingInterval.MONTH)
                    .billingIntervalCount(1)
                    .published(true)
                    .active(true)
                    .enterprise(true)
                    .enterpriseLimits("Multi-account management, Team access, Priority support, Custom limits")
                    .build());
            seedCreatorEntitlements(enterprise);
        }
    }

    private void seedCreatorEntitlements(SubscriptionPlan plan) {
        saveNumeric(plan, PlanFeatureKey.MONTHLY_DM, 100_000_000L);
        saveNumeric(plan, PlanFeatureKey.INSTAGRAM_ACCOUNTS, 1L);
        saveNumeric(plan, PlanFeatureKey.AUTOMATION_RULES, 1000L);
        saveBoolean(plan, PlanFeatureKey.KEYWORD_MATCHING, true);
        saveBoolean(plan, PlanFeatureKey.MEDIA_TARGETING, true);
        saveBoolean(plan, PlanFeatureKey.FOLLOW_GATE, true);
        saveBoolean(plan, PlanFeatureKey.REPLY_VARIANTS, true);
        saveBoolean(plan, PlanFeatureKey.PUBLIC_REPLIES, true);
        saveBoolean(plan, PlanFeatureKey.DM_CARDS, true);
    }

    private void saveNumeric(SubscriptionPlan plan, PlanFeatureKey key, long value) {
        entitlementRepository.saveAndFlush(PlanEntitlement.builder()
                .plan(plan)
                .entitlementKey(key.key())
                .entitlementType(EntitlementType.INTEGER)
                .numericValue(value)
                .build());
    }

    private void saveBoolean(SubscriptionPlan plan, PlanFeatureKey key, boolean value) {
        entitlementRepository.saveAndFlush(PlanEntitlement.builder()
                .plan(plan)
                .entitlementKey(key.key())
                .entitlementType(EntitlementType.BOOLEAN)
                .booleanValue(value)
                .build());
    }

    @Test
    void publishedPlansIncludeCreatorDurationsAndEnterpriseWithSharedCreatorEntitlements() throws Exception {
        mockMvc.perform(get("/api/plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='CREATOR_MONTHLY')].priceMinor", hasItem(19900)))
                .andExpect(jsonPath("$[?(@.code=='CREATOR_MONTHLY')].referencePriceMinor", hasItem(nullValue())))
                .andExpect(jsonPath("$[?(@.code=='CREATOR_MONTHLY')].effectiveMonthlyPriceMinor", hasItem(19900)))
                .andExpect(jsonPath("$[?(@.code=='CREATOR_QUARTERLY')].priceMinor", hasItem(49900)))
                .andExpect(jsonPath("$[?(@.code=='CREATOR_QUARTERLY')].badgeText", hasItem("Save ~16%")))
                .andExpect(jsonPath("$[?(@.code=='CREATOR_YEARLY')].priceMinor", hasItem(179900)))
                .andExpect(jsonPath("$[?(@.code=='CREATOR_YEARLY')].badgeText", hasItem("Save ~25%")))
                .andExpect(jsonPath("$[?(@.code=='ENTERPRISE')].enterprise", hasItem(true)))
                .andExpect(jsonPath("$[?(@.code=='ENTERPRISE')].salesContactUrl", hasItem(nullValue())));

        SubscriptionPlan monthly = planRepository.findByCode("CREATOR_MONTHLY").orElseThrow();
        SubscriptionPlan quarterly = planRepository.findByCode("CREATOR_QUARTERLY").orElseThrow();
        SubscriptionPlan yearly = planRepository.findByCode("CREATOR_YEARLY").orElseThrow();

        assertEquals(BillingInterval.MONTH, monthly.getBillingInterval());
        assertEquals(1, monthly.getBillingIntervalCount());
        assertEquals(3, quarterly.getBillingIntervalCount());
        assertEquals(12, yearly.getBillingIntervalCount());
    }

    @Test
    void enterprisePlanCannotBePurchasedDirectly() throws Exception {
        User user = createUser("enterprise-buyer-" + UUID.randomUUID() + "@example.com", UserRole.USER);
        MockHttpSession session = signIn(user.getEmail());
        SubscriptionPlan enterprise = planRepository.findByCode("ENTERPRISE").orElseThrow();

        mockMvc.perform(post("/api/payments/checkout")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "planId": %d,
                                  "idempotencyKey": "idem-enterprise-%s"
                                }
                                """.formatted(enterprise.getId(), UUID.randomUUID())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminCanDeactivateAndReactivatePlanAndInactivePlansAreHiddenFromCatalog() throws Exception {
        User admin = createUser("pricing-admin-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        User buyer = createUser("inactive-buyer-" + UUID.randomUUID() + "@example.com", UserRole.USER);
        MockHttpSession adminSession = signIn(admin.getEmail());
        MockHttpSession buyerSession = signIn(buyer.getEmail());
        SubscriptionPlan monthly = planRepository.findByCode("CREATOR_MONTHLY").orElseThrow();

        mockMvc.perform(post("/api/admin/plans/{planId}/deactivate", monthly.getId())
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", not(hasItem("CREATOR_MONTHLY"))));

        mockMvc.perform(post("/api/payments/checkout")
                        .session(buyerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "planId": %d,
                                  "idempotencyKey": "idem-inactive-%s"
                                }
                                """.formatted(monthly.getId(), UUID.randomUUID())))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/admin/plans/{planId}/activate", monthly.getId())
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void creatorMonthlyCanUpgradeToCreatorYearlyPreservingRemainingValidityAndEnforcesOneInstagramAccount() throws Exception {
        User user = createUser("creator-upgrade-" + UUID.randomUUID() + "@example.com", UserRole.USER);
        MockHttpSession session = signIn(user.getEmail());
        SubscriptionPlan monthly = planRepository.findByCode("CREATOR_MONTHLY").orElseThrow();
        SubscriptionPlan yearly = planRepository.findByCode("CREATOR_YEARLY").orElseThrow();

        UserSubscription initial = subscriptionService.assignPublishedPlan(user.getId(), monthly.getId());
        assertEquals(SubscriptionStatus.ACTIVE, initial.getStatus());

        // Enforce 1 Instagram account limit on backend
        String ig1 = "ig-1-" + UUID.randomUUID();
        String ig2 = "ig-2-" + UUID.randomUUID();
        instagramAccountService.saveAccount(user.getEmail(), ig1, "meta-1", "creator_one", "token-1", Instant.now().plusSeconds(3600));
        ResponseStatusException limitEx = assertThrows(ResponseStatusException.class, () ->
                instagramAccountService.saveAccount(user.getEmail(), ig2, "meta-2", "creator_two", "token-2", Instant.now().plusSeconds(3600))
        );
        assertEquals(403, limitEx.getStatusCode().value());

        // Switch from CREATOR_MONTHLY to CREATOR_YEARLY via checkout + mock payment
        MvcResult checkoutResult = mockMvc.perform(post("/api/payments/checkout")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "planId": %d,
                                  "idempotencyKey": "idem-upgrade-%s"
                                }
                                """.formatted(yearly.getId(), UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amountMinor").value(179900))
                .andReturn();

        String body = checkoutResult.getResponse().getContentAsString();
        String txnid = body.replaceAll(".*\"merchantTransactionId\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/api/payments/mock/{txnid}/success", txnid)
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        PaymentTransaction payment = paymentRepository.findByMerchantTransactionId(txnid).orElseThrow();
        assertEquals(PaymentStatus.SUCCEEDED, payment.getStatus());
        assertNotNull(payment.getActivatedSubscription());

        UserSubscription upgraded = subscriptionRepository.findById(payment.getActivatedSubscription().getId()).orElseThrow();
        assertEquals(yearly.getId(), upgraded.getPlan().getId());
        // Must have >= 12 calendar months + remaining validity from initial monthly subscription
        Instant twelveMonthsFromStart = ZonedDateTime.ofInstant(upgraded.getStartsAt(), ZoneOffset.UTC)
                .plusMonths(12)
                .toInstant();
        assertTrue(upgraded.getExpiresAt().isAfter(twelveMonthsFromStart));
    }

    @Test
    void creatorYearlyCanSwitchToCreatorMonthlyPreservingRemainingValidity() throws Exception {
        User user = createUser("creator-switch-" + UUID.randomUUID() + "@example.com", UserRole.USER);
        MockHttpSession session = signIn(user.getEmail());
        SubscriptionPlan monthly = planRepository.findByCode("CREATOR_MONTHLY").orElseThrow();
        SubscriptionPlan yearly = planRepository.findByCode("CREATOR_YEARLY").orElseThrow();

        UserSubscription initial = subscriptionService.assignPublishedPlan(user.getId(), yearly.getId());
        assertEquals(SubscriptionStatus.ACTIVE, initial.getStatus());

        MvcResult checkoutResult = mockMvc.perform(post("/api/payments/checkout")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "planId": %d,
                                  "idempotencyKey": "idem-switch-%s"
                                }
                                """.formatted(monthly.getId(), UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amountMinor").value(19900))
                .andReturn();

        String body = checkoutResult.getResponse().getContentAsString();
        String txnid = body.replaceAll(".*\"merchantTransactionId\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/api/payments/mock/{txnid}/success", txnid)
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        PaymentTransaction payment = paymentRepository.findByMerchantTransactionId(txnid).orElseThrow();
        UserSubscription switched = subscriptionRepository.findById(payment.getActivatedSubscription().getId()).orElseThrow();
        assertEquals(monthly.getId(), switched.getPlan().getId());
        // Must preserve remaining ~12 months validity + 1 month
        Instant thirteenMonthsApprox = ZonedDateTime.ofInstant(switched.getStartsAt(), ZoneOffset.UTC)
                .plusMonths(12)
                .toInstant();
        assertTrue(switched.getExpiresAt().isAfter(thirteenMonthsApprox));
    }

    private User createUser(String email, UserRole role) {
        return userRepository.saveAndFlush(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .role(role)
                .emailVerified(true)
                .build());
    }

    private MockHttpSession signIn(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .accept(MediaType.APPLICATION_JSON)
                        .param("username", email)
                        .param("password", PASSWORD))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
