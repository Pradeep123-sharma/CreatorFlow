package com.autodm.controller;

import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.entity.MessageDelivery;
import com.autodm.entity.User;
import com.autodm.enums.MatchType;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;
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
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DashboardAndDeliveryControllerTest {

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
    private InstagramAccountService accountService;

    @Autowired
    private AutomationRuleService ruleService;

    @Autowired
    private InstagramWebhookEventRepository eventRepository;

    @Autowired
    private MessageDeliveryRepository deliveryRepository;

    @Autowired
    private com.autodm.repository.SubscriptionPlanRepository planRepository;

    @Autowired
    private com.autodm.repository.PlanEntitlementRepository entitlementRepository;

    @Autowired
    private com.autodm.service.SubscriptionService subscriptionService;

    private MockMvc mockMvc;

    private String emailA;
    private String emailB;
    private User userA;
    private User userB;
    private InstagramAccount accountA;
    private InstagramAccount accountB;

    @BeforeEach
    void setUp() throws SQLException {
        com.autodm.TestDatabaseGuard.assertTestDatabase(dataSource);

        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        emailA = "dash-a-" + UUID.randomUUID() + "@example.com";
        emailB = "dash-b-" + UUID.randomUUID() + "@example.com";

        userA = userRepository.saveAndFlush(User.builder().email(emailA).passwordHash("hash").build());
        userB = userRepository.saveAndFlush(User.builder().email(emailB).passwordHash("hash").build());
        com.autodm.TestPlanHelper.grantFullTestPlan(
                planRepository, entitlementRepository, subscriptionService, userA.getId(), userB.getId()
        );

        String igA = "178414" + Math.abs(UUID.randomUUID().getMostSignificantBits());
        String igB = "178414" + Math.abs(UUID.randomUUID().getMostSignificantBits());

        accountService.saveAccount(emailA, igA, "creator_a", "secret-token-a", null);
        accountService.saveAccount(emailB, igB, "creator_b", "secret-token-b", null);
        accountRepository.flush();

        accountA = accountRepository.findByIgUserId(igA).orElseThrow();
        accountB = accountRepository.findByIgUserId(igB).orElseThrow();
    }

    @Test
    void shouldRejectUnauthenticatedDashboardAndDeliveries() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/deliveries").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnUserScopedDashboardSummaryAndDeliveryHistory() throws Exception {
        var ruleA1 = ruleService.createRule(emailA, new CreateAutomationRuleRequest(
                accountA.getId(), "Link Rule", "LINK", MatchType.EXACT, null, "Here is the link!", true, 10
        ));
        ruleService.createRule(emailA, new CreateAutomationRuleRequest(
                accountA.getId(), "Paused Rule", "PRICE", MatchType.CONTAINS, null, "Price details", false, 20
        ));
        ruleService.createRule(emailB, new CreateAutomationRuleRequest(
                accountB.getId(), "Other Rule", "INFO", MatchType.EXACT, null, "Other reply", true, 10
        ));

        var eventA1 = eventRepository.saveAndFlush(InstagramWebhookEvent.builder()
                .user(userA)
                .instagramAccount(accountA)
                .igAccountId(accountA.getIgUserId())
                .commentId("c-a1-" + UUID.randomUUID())
                .commentText("LINK")
                .commenterId("1001")
                .commenterUsername("fan_one")
                .mediaId("9001")
                .eventTimestamp(Instant.now().getEpochSecond())
                .status(WebhookEventStatus.PROCESSED)
                .build());

        var eventA2 = eventRepository.saveAndFlush(InstagramWebhookEvent.builder()
                .user(userA)
                .instagramAccount(accountA)
                .igAccountId(accountA.getIgUserId())
                .commentId("c-a2-" + UUID.randomUUID())
                .commentText("LINK please")
                .commenterId("1002")
                .commenterUsername("fan_two")
                .mediaId("9001")
                .eventTimestamp(Instant.now().getEpochSecond())
                .status(WebhookEventStatus.FAILED)
                .build());

        var eventB1 = eventRepository.saveAndFlush(InstagramWebhookEvent.builder()
                .user(userB)
                .instagramAccount(accountB)
                .igAccountId(accountB.getIgUserId())
                .commentId("c-b1-" + UUID.randomUUID())
                .commentText("INFO")
                .commenterId("2001")
                .commenterUsername("other_fan")
                .mediaId("9002")
                .eventTimestamp(Instant.now().getEpochSecond())
                .status(WebhookEventStatus.PROCESSED)
                .build());

        deliveryRepository.saveAndFlush(MessageDelivery.builder()
                .webhookEvent(eventA1)
                .user(userA)
                .instagramAccount(accountA)
                .igAccountId(accountA.getIgUserId())
                .commentId(eventA1.getCommentId())
                .replyMessage("Here is the link!")
                .status(MessageDeliveryStatus.SENT)
                .attemptCount(1)
                .metaMessageId("mid.123")
                .metaRecipientId("1001")
                .sentAt(Instant.now())
                .build());

        deliveryRepository.saveAndFlush(MessageDelivery.builder()
                .webhookEvent(eventA2)
                .user(userA)
                .instagramAccount(null)
                .igAccountId(accountA.getIgUserId())
                .commentId(eventA2.getCommentId())
                .replyMessage("Here is the link!")
                .status(MessageDeliveryStatus.UNKNOWN)
                .attemptCount(1)
                .errorCode("META_DELIVERY_UNKNOWN")
                .build());

        deliveryRepository.saveAndFlush(MessageDelivery.builder()
                .webhookEvent(eventB1)
                .user(userB)
                .instagramAccount(accountB)
                .igAccountId(accountB.getIgUserId())
                .commentId(eventB1.getCommentId())
                .replyMessage("Other reply")
                .status(MessageDeliveryStatus.SENT)
                .attemptCount(1)
                .build());


        mockMvc.perform(get("/api/dashboard/summary")
                        .with(user(emailA))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connectedAccountsCount").value(1))
                .andExpect(jsonPath("$.totalRulesCount").value(2))
                .andExpect(jsonPath("$.activeRulesCount").value(1))
                .andExpect(jsonPath("$.totalWebhookEventsCount").value(2))
                .andExpect(jsonPath("$.processedWebhookEventsCount").value(1))
                .andExpect(jsonPath("$.failedWebhookEventsCount").value(1))
                .andExpect(jsonPath("$.acceptedRepliesCount").value(1))
                .andExpect(jsonPath("$.unknownDeliveriesCount").value(1))
                .andExpect(jsonPath("$.recentDeliveries.length()").value(2));


        mockMvc.perform(get("/api/deliveries")
                        .with(user(emailA))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].accessToken").doesNotExist());


        mockMvc.perform(get("/api/deliveries")
                        .with(user(emailA))
                        .param("status", "UNKNOWN")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].errorCode").value("META_DELIVERY_UNKNOWN"));


        mockMvc.perform(get("/api/deliveries")
                        .with(user(emailA))
                        .param("search", "META_DELIVERY_UNKNOWN")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}
