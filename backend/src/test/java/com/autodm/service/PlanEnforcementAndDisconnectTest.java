package com.autodm.service;

import com.autodm.dto.AutomationReplyVariantRequest;
import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.CheckoutResult;
import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.dto.PaymentResponse;
import com.autodm.dto.PrivateReplyExecutionResult;
import com.autodm.dto.PrivateReplyEligibilityResult;
import com.autodm.dto.SelectedAutomationRule;
import com.autodm.entity.AutomationKeyword;
import com.autodm.entity.AutomationReplyVariant;
import com.autodm.entity.AutomationRule;
import com.autodm.entity.DeliveryQuotaReservation;
import com.autodm.entity.InstagramAccount;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.entity.MonthlyDmUsage;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.User;
import com.autodm.entity.UserSubscription;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.MatchType;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PlanFeatureKey;
import com.autodm.enums.QuotaReservationOutcome;
import com.autodm.enums.QuotaReservationStatus;
import com.autodm.enums.SubscriptionStatus;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.gateway.PayUPaymentGateway;
import com.autodm.repository.AutomationRuleRepository;
import com.autodm.repository.DeliveryQuotaReservationRepository;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MonthlyDmUsageRepository;
import com.autodm.repository.MonthlyIgAccountDmUsageRepository;
import com.autodm.repository.MonthlyUserDmUsageRepository;
import com.autodm.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanEnforcementAndDisconnectTest {

    @Test
    void instagramAccountServiceBlocksNewAccountWhenLimitReached() {
        var accountRepo = mock(InstagramAccountRepository.class);
        var userRepo = mock(UserRepository.class);
        var encryption = mock(EncryptionService.class);
        var oauth = mock(InstagramOAuthService.class);
        var ruleCache = mock(AutomationRuleCache.class);
        var mediaCache = mock(InstagramMediaCache.class);
        var entitlementService = mock(EntitlementService.class);
        var usageService = mock(MonthlyDmUsageService.class);

        User user = User.builder().id(10L).email("creator@example.com").build();
        when(userRepo.findByEmailForUpdate("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepo.findByIgUserId("ig-new")).thenReturn(Optional.empty());
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.INSTAGRAM_ACCOUNTS.key()))
                .thenReturn(EntitlementResult.available(1L));
        when(accountRepo.countByUserId(10L)).thenReturn(1L);

        var service = new InstagramAccountService(
                accountRepo, userRepo, encryption, oauth, ruleCache, mediaCache, entitlementService, usageService
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.saveAccount("creator@example.com", "ig-new", "new_handle", "tok", Instant.now().plusSeconds(3600))
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(accountRepo, never()).save(any());
    }

    @Test
    void instagramAccountServiceAllowsFirstAccountWithoutSubscriptionButBlocksSecond() {
        var accountRepo = mock(InstagramAccountRepository.class);
        var userRepo = mock(UserRepository.class);
        var encryption = mock(EncryptionService.class);
        var oauth = mock(InstagramOAuthService.class);
        var ruleCache = mock(AutomationRuleCache.class);
        var mediaCache = mock(InstagramMediaCache.class);
        var entitlementService = mock(EntitlementService.class);
        var usageService = mock(MonthlyDmUsageService.class);

        User user = User.builder().id(10L).email("creator@example.com").build();
        when(userRepo.findByEmailForUpdate("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepo.findByIgUserId("ig-1")).thenReturn(Optional.empty());
        when(accountRepo.findByIgUserId("ig-2")).thenReturn(Optional.empty());
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.INSTAGRAM_ACCOUNTS.key()))
                .thenReturn(EntitlementResult.unavailable(EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION));
        when(encryption.encrypt("tok")).thenReturn("enc-tok");
        when(accountRepo.save(any())).thenAnswer(inv -> {
            InstagramAccount saved = inv.getArgument(0);
            saved.setId(55L);
            return saved;
        });

        var service = new InstagramAccountService(
                accountRepo, userRepo, encryption, oauth, ruleCache, mediaCache, entitlementService, usageService
        );

        // First account succeeds even with NO_ACTIVE_SUBSCRIPTION
        when(accountRepo.countByUserId(10L)).thenReturn(0L);
        service.saveAccount("creator@example.com", "ig-1", "first_handle", "tok", Instant.now().plusSeconds(3600));
        verify(accountRepo).save(any());

        // Second account is blocked until plan is upgraded
        when(accountRepo.countByUserId(10L)).thenReturn(1L);
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.saveAccount("creator@example.com", "ig-2", "second_handle", "tok", Instant.now().plusSeconds(3600))
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void instagramAccountServiceRelinksUsageOnSave() {
        var accountRepo = mock(InstagramAccountRepository.class);
        var userRepo = mock(UserRepository.class);
        var encryption = mock(EncryptionService.class);
        var oauth = mock(InstagramOAuthService.class);
        var ruleCache = mock(AutomationRuleCache.class);
        var mediaCache = mock(InstagramMediaCache.class);
        var entitlementService = mock(EntitlementService.class);
        var usageService = mock(MonthlyDmUsageService.class);

        User user = User.builder().id(10L).email("creator@example.com").build();
        when(userRepo.findByEmailForUpdate("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepo.findByIgUserId("ig-1")).thenReturn(Optional.empty());
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.INSTAGRAM_ACCOUNTS.key()))
                .thenReturn(EntitlementResult.available(2L));
        when(accountRepo.countByUserId(10L)).thenReturn(0L);
        when(encryption.encrypt("tok")).thenReturn("enc-tok");
        when(accountRepo.save(any())).thenAnswer(inv -> {
            InstagramAccount saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        var service = new InstagramAccountService(
                accountRepo, userRepo, encryption, oauth, ruleCache, mediaCache, entitlementService, usageService
        );

        service.saveAccount("creator@example.com", "ig-1", "creator_handle", "tok", Instant.now().plusSeconds(3600));

        verify(usageService).relinkAccountUsage(10L, "ig-1", 99L);
    }

    @Test
    void monthlyDmUsageServicePreservesDisconnectedAccountCountsInUserTotal() {
        var usageRepo = mock(MonthlyDmUsageRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneId.of("Asia/Kolkata"));

        when(usageRepo.sumSentCountByUserIdAndUsageMonth(10L, "2026-12")).thenReturn(45L);
        when(usageRepo.findAllByUserIdAndUsageMonth(10L, "2026-12")).thenReturn(List.of(
                MonthlyDmUsage.builder().userId(10L).instagramAccountId(null).igUserId("ig-old").usageMonth("2026-12").sentCount(45L).build()
        ));

        var service = new MonthlyDmUsageService(usageRepo, accountRepo, fixedClock);

        assertEquals(45L, service.getTotalSentCountForUser(10L));
        assertTrue(service.getSentCountMapForUser(10L).isEmpty());
    }

    @Test
    void privateReplyExecutionSkipsWhenMonthlyDmQuotaExhausted() {
        var eligibilityService = mock(PrivateReplyEligibilityService.class);
        var selectionService = mock(AutomationRuleSelectionService.class);
        var messagingClient = mock(InstagramMessagingClient.class);
        var tokenService = mock(InstagramAccessTokenService.class);
        var finalEligibility = mock(FinalPrivateReplyEligibilityService.class);
        var reservationService = mock(MessageDeliveryReservationService.class);
        var statusService = mock(MessageDeliveryStatusService.class);
        var quotaService = mock(UsageQuotaService.class);
        var entitlementService = mock(EntitlementService.class);

        SelectedAutomationRule rule = new SelectedAutomationRule(
                1L, 11L, null, null, 10L, 5L, "ig-1", "comment-1", "media-1", "commenter-1",
                "Here is the link!", null, null, false, null, null, null,
                "creator", "Rule 1", "commenter", "LINK"
        );

        when(messagingClient.isMessagingEnabled()).thenReturn(true);
        when(eligibilityService.evaluateById(100L)).thenReturn(new PrivateReplyEligibilityResult(true, "ELIGIBLE"));
        when(selectionService.selectRule(100L)).thenReturn(Optional.of(rule));
        when(tokenService.getAccessToken(10L, 5L, "ig-1")).thenReturn("access-tok");
        when(finalEligibility.evaluate("ig-1", "comment-1", "media-1", "commenter-1", "access-tok"))
                .thenReturn(new PrivateReplyEligibilityResult(true, "ELIGIBLE"));
        when(reservationService.reserveDelivery(100L, 1L, 11L, "ig-1", "comment-1", "Here is the link!"))
                .thenReturn(Optional.of(500L));
        when(reservationService.claimDelivery(500L)).thenReturn(true);
        when(quotaService.reserve(10L, 100L, 500L, PlanFeatureKey.MONTHLY_DM.key(), "ig-1"))
                .thenReturn(QuotaReservationOutcome.QUOTA_EXHAUSTED);

        var service = new PrivateReplyExecutionService(
                eligibilityService,
                selectionService,
                messagingClient,
                tokenService,
                finalEligibility,
                reservationService,
                statusService,
                JsonMapper.builder().build(),
                AccountReplyRateLimiter.unlimited(),
                null,
                null,
                quotaService,
                entitlementService
        );

        PrivateReplyExecutionResult result = service.executePrivateReply(100L);

        assertEquals("SKIPPED", result.status());
        assertEquals("MONTHLY_DM_QUOTA_EXHAUSTED", result.reason());
        verify(statusService).markSkipped(500L, "MONTHLY_DM_QUOTA_EXHAUSTED");
        verify(messagingClient, never()).sendPrivateReply(any(), any(), any(), any());
    }

    @Test
    void automationRuleServiceBlocksRuleCreationOverPlanLimitAndDisallowedFeatures() {
        var ruleRepo = mock(AutomationRuleRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        var userRepo = mock(UserRepository.class);
        var em = mock(EntityManager.class);
        var cache = mock(AutomationRuleCache.class);
        var entitlementService = mock(EntitlementService.class);

        User user = User.builder().id(10L).email("creator@example.com").build();
        InstagramAccount account = InstagramAccount.builder().id(5L).user(user).igUserId("ig-1").username("creator").build();

        when(userRepo.findByEmail("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepo.findById(5L)).thenReturn(Optional.of(account));
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.AUTOMATION_RULES.key()))
                .thenReturn(EntitlementResult.available(1L));
        when(ruleRepo.countByInstagramAccount_User_Id(10L)).thenReturn(1L);

        var service = new AutomationRuleService(ruleRepo, accountRepo, userRepo, em, cache, entitlementService);

        CreateAutomationRuleRequest req = new CreateAutomationRuleRequest(
                5L, "Rule 2", "LINK", MatchType.EXACT, null, null, null,
                "Hello!", List.of(new AutomationReplyVariantRequest("Hello!")),
                null, null, true, 100, false, null, null, null
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createRule("creator@example.com", req)
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());

        // Also verify boolean feature blocking when rule count is under limit
        when(ruleRepo.countByInstagramAccount_User_Id(10L)).thenReturn(0L);
        when(entitlementService.hasFeature(10L, PlanFeatureKey.KEYWORD_MATCHING.key()))
                .thenReturn(EntitlementResult.available(true));
        when(entitlementService.hasFeature(10L, PlanFeatureKey.FOLLOW_GATE.key()))
                .thenReturn(EntitlementResult.available(false));

        CreateAutomationRuleRequest followGateReq = new CreateAutomationRuleRequest(
                5L, "Rule FG", "LINK", MatchType.EXACT, null, null, null,
                "Hello!", List.of(new AutomationReplyVariantRequest("Hello!")),
                null, null, true, 100, true, "Follow first!", null, null
        );

        ResponseStatusException fgEx = assertThrows(
                ResponseStatusException.class,
                () -> service.createRule("creator@example.com", followGateReq)
        );
        assertEquals(HttpStatus.FORBIDDEN, fgEx.getStatusCode());
        verify(ruleRepo, never()).saveAndFlush(any(AutomationRule.class));
    }

    @Test
    void paymentServiceActivatesFreePlanWithoutGatewayCall() {
        var props = new com.autodm.config.PaymentProperties();
        props.setProvider(com.autodm.enums.PaymentProviderMode.PAYU);
        var persistence = mock(PaymentPersistenceService.class);
        var gateway = mock(PayUPaymentGateway.class);
        var subscriptionService = mock(SubscriptionService.class);

        when(gateway.provider()).thenReturn(PaymentProvider.PAYU);
        when(gateway.isConfigured()).thenReturn(true);

        PaymentTransaction created = PaymentTransaction.builder()
                .id(77L)
                .merchantTransactionId("cf_free_77")
                .user(User.builder().id(10L).email("creator@example.com").build())
                .amountMinor(0L)
                .currency("INR")
                .status(PaymentStatus.CREATED)
                .provider(PaymentProvider.PAYU)
                .build();
        PaymentTransaction succeeded = PaymentTransaction.builder()
                .id(77L)
                .merchantTransactionId("cf_free_77")
                .user(created.getUser())
                .amountMinor(0L)
                .currency("INR")
                .status(PaymentStatus.SUCCEEDED)
                .provider(PaymentProvider.PAYU)
                .build();
        PaymentResponse expectedResponse = new PaymentResponse(
                77L, "cf_free_77", PaymentProvider.PAYU, PaymentStatus.SUCCEEDED,
                0L, "INR", "Free Plan", 0L, "INR", BillingInterval.MONTH, 1,
                Instant.now(), Instant.now(), null, null, 555L
        );

        CheckoutRequest request = new CheckoutRequest(1L, "idem-1", "Abhay", "9999999999");
        when(persistence.createCheckout("creator@example.com", request, gateway))
                .thenReturn(new PaymentPersistenceService.CheckoutRecord(created, true));
        when(persistence.markFreeCheckoutSucceeded(77L)).thenReturn(succeeded);
        when(subscriptionService.activateFromVerifiedPayment(77L, 10L))
                .thenReturn(UserSubscription.builder().id(555L).build());
        when(persistence.findPayment("creator@example.com", "cf_free_77")).thenReturn(succeeded);
        when(persistence.toResponse(succeeded, null)).thenReturn(expectedResponse);

        var service = new PaymentService(props, persistence, List.of(gateway), List.of(), subscriptionService);
        CheckoutResult result = service.createCheckout("creator@example.com", request);

        assertEquals(PaymentStatus.SUCCEEDED, result.payment().status());
        assertEquals(555L, result.payment().activatedSubscriptionId());
        verify(gateway, never()).initiate(any());
    }

    @Test
    void webhookWorkerReleasesQuotaWhenRateLimitedRetriesExhaustedButPreservesUnknown() {
        var claimService = mock(WebhookEventClaimService.class);
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var executionService = mock(PrivateReplyExecutionService.class);
        var quotaService = mock(UsageQuotaService.class);

        when(claimService.claimPendingBatch(eq(10), eq(60), any())).thenReturn(List.of(101L, 102L), List.of());
        when(executionService.executePrivateReply(101L))
                .thenReturn(new PrivateReplyExecutionResult(101L, null, "BLOCKED", "META_HTTP_429"));
        when(eventRepo.findRetryCountById(101L)).thenReturn(5);
        when(eventRepo.scheduleRetry(eq(101L), any(Integer.class), eq("META_HTTP_429"), eq(5))).thenReturn(0);

        when(executionService.executePrivateReply(102L))
                .thenReturn(new PrivateReplyExecutionResult(102L, 902L, "UNKNOWN", "META_HTTP_500"));

        var worker = new InstagramWebhookWorker(
                claimService, eventRepo, executionService, null, quotaService,
                10, 1, 60, 1, false, 5, 1, 5
        );
        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "messagingEnabled", true);

        worker.processPendingEvents();

        verify(eventRepo).completeEvent(101L, "FAILED");
        verify(quotaService).releaseReservedForWebhookEvent(101L);

        verify(eventRepo).completeEvent(102L, "FAILED");
        verify(quotaService, never()).releaseReservedForWebhookEvent(102L);
    }

    @Test
    void ruleSelectionEnforcesDowngradeLimitsAndRestoresOnUpgrade() {
        var ruleRepo = mock(AutomationRuleRepository.class);
        var eventRepo = mock(InstagramWebhookEventRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        var entitlementService = mock(EntitlementService.class);
        var matchingService = new KeywordMatchingService();

        User user = User.builder().id(10L).email("creator@example.com").build();
        InstagramAccount acc1 = InstagramAccount.builder().id(1L).user(user).igUserId("ig-1").username("first").build();
        InstagramAccount acc2 = InstagramAccount.builder().id(2L).user(user).igUserId("ig-2").username("second").build();

        AutomationRule topRule = AutomationRule.builder()
                .id(100L).instagramAccount(acc1).name("Top Rule").active(true).priority(10)
                .createdAt(Instant.parse("2026-12-01T00:00:00Z"))
                .build();
        topRule.replaceKeywords(List.of(AutomationKeyword.builder().keyword("LINK").matchType(MatchType.EXACT).build()));
        topRule.replaceReplyVariants(List.of(
                AutomationReplyVariant.builder().id(1L).replyMessage("Primary").weight(1).position(0).active(true).build(),
                AutomationReplyVariant.builder().id(2L).replyMessage("Secondary").weight(1).position(1).active(true).build()
        ));

        AutomationRule excessRule = AutomationRule.builder()
                .id(101L).instagramAccount(acc1).name("Second Rule").active(true).priority(20)
                .mediaId("media-99")
                .createdAt(Instant.parse("2026-12-01T00:00:00Z"))
                .build();
        excessRule.replaceKeywords(List.of(AutomationKeyword.builder().keyword("VIP").matchType(MatchType.EXACT).build()));
        excessRule.replaceReplyVariants(List.of(
                AutomationReplyVariant.builder().id(3L).replyMessage("VIP reply").weight(1).position(0).active(true).build()
        ));

        InstagramWebhookEvent eventAcc2 = InstagramWebhookEvent.builder()
                .id(501L).user(user).instagramAccount(acc2).igAccountId("ig-2")
                .commentId("c-2").commentText("LINK").mediaId("media-1").status(WebhookEventStatus.PENDING)
                .createdAt(Instant.parse("2026-12-10T00:00:00Z"))
                .build();
        InstagramWebhookEvent eventExcessRule = InstagramWebhookEvent.builder()
                .id(502L).user(user).instagramAccount(acc1).igAccountId("ig-1")
                .commentId("c-1").commentText("VIP").mediaId("media-99").status(WebhookEventStatus.PENDING)
                .createdAt(Instant.parse("2026-12-10T00:00:00Z"))
                .build();
        InstagramWebhookEvent eventTopRule = InstagramWebhookEvent.builder()
                .id(503L).user(user).instagramAccount(acc1).igAccountId("ig-1")
                .commentId("c-3").commentText("LINK").mediaId("media-1").status(WebhookEventStatus.PENDING)
                .createdAt(Instant.parse("2026-12-10T00:00:00Z"))
                .build();

        when(eventRepo.findById(501L)).thenReturn(Optional.of(eventAcc2));
        when(eventRepo.findById(502L)).thenReturn(Optional.of(eventExcessRule));
        when(eventRepo.findById(503L)).thenReturn(Optional.of(eventTopRule));
        when(accountRepo.findAllByUserIdOrderByIdAsc(10L)).thenReturn(List.of(acc1, acc2));
        when(ruleRepo.findActiveRuleIdsByUserIdOrdered(10L)).thenReturn(List.of(100L, 101L));
        when(ruleRepo.findActiveRulesForAccount(1L, 10L)).thenReturn(List.of(topRule, excessRule));
        when(ruleRepo.findActiveRulesForAccount(2L, 10L)).thenReturn(List.of(topRule));

        // Downgraded plan: 1 IG account, 1 rule, no media_targeting, no reply_variants
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.INSTAGRAM_ACCOUNTS.key()))
                .thenReturn(EntitlementResult.available(1L));
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.AUTOMATION_RULES.key()))
                .thenReturn(EntitlementResult.available(1L));
        when(entitlementService.hasFeature(10L, PlanFeatureKey.KEYWORD_MATCHING.key()))
                .thenReturn(EntitlementResult.available(true));
        when(entitlementService.hasFeature(10L, PlanFeatureKey.MEDIA_TARGETING.key()))
                .thenReturn(EntitlementResult.available(false));
        when(entitlementService.hasFeature(10L, PlanFeatureKey.REPLY_VARIANTS.key()))
                .thenReturn(EntitlementResult.available(false));

        var service = new AutomationRuleSelectionService(
                ruleRepo, eventRepo, matchingService, new AutomationRuleCache(0), entitlementService, accountRepo
        );

        // Excess 2nd account is blocked
        assertTrue(service.selectRule(501L).isEmpty());
        // Excess 2nd rule (and media-targeted) is blocked
        assertTrue(service.selectRule(502L).isEmpty());
        // Top rule on 1st account works, deterministically using first variant only
        var selectedDowngraded = service.selectRule(503L);
        assertTrue(selectedDowngraded.isPresent());
        assertEquals("Primary", selectedDowngraded.get().replyMessage());

        // Upgraded plan restores 2nd account and 2nd rule + media_targeting without recreating anything
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.INSTAGRAM_ACCOUNTS.key()))
                .thenReturn(EntitlementResult.available(2L));
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.AUTOMATION_RULES.key()))
                .thenReturn(EntitlementResult.available(2L));
        when(entitlementService.hasFeature(10L, PlanFeatureKey.MEDIA_TARGETING.key()))
                .thenReturn(EntitlementResult.available(true));

        assertTrue(service.selectRule(502L).isPresent());
        assertFalse(service.selectRule(503L).isEmpty());
    }

    @Test
    void instagramAccountServiceRespectsExplicitZeroLimit() {
        var accountRepo = mock(InstagramAccountRepository.class);
        var userRepo = mock(UserRepository.class);
        var encryption = mock(EncryptionService.class);
        var oauth = mock(InstagramOAuthService.class);
        var ruleCache = mock(AutomationRuleCache.class);
        var mediaCache = mock(InstagramMediaCache.class);
        var entitlementService = mock(EntitlementService.class);
        var usageService = mock(MonthlyDmUsageService.class);

        User user = User.builder().id(10L).email("creator@example.com").build();
        when(userRepo.findByEmailForUpdate("creator@example.com")).thenReturn(Optional.of(user));
        when(accountRepo.findByIgUserId("ig-1")).thenReturn(Optional.empty());
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.INSTAGRAM_ACCOUNTS.key()))
                .thenReturn(EntitlementResult.available(0L));
        when(accountRepo.countByUserId(10L)).thenReturn(0L);

        var service = new InstagramAccountService(
                accountRepo, userRepo, encryption, oauth, ruleCache, mediaCache, entitlementService, usageService
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.saveAccount("creator@example.com", "ig-1", "first_handle", "tok", Instant.now().plusSeconds(3600))
        );
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(accountRepo, never()).save(any());
    }

    @Test
    void usageQuotaServiceEnforcesIgAccountCapForFreePlansOnlyAndPreservesUnknownAndCommittedOnRelease() {
        var entitlementService = mock(EntitlementService.class);
        var userUsageRepo = mock(MonthlyUserDmUsageRepository.class);
        var reservationRepo = mock(DeliveryQuotaReservationRepository.class);
        var userRepo = mock(UserRepository.class);
        var igUsageRepo = mock(MonthlyIgAccountDmUsageRepository.class);
        var subscriptionService = mock(SubscriptionService.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneId.of("Asia/Kolkata"));

        User user = User.builder().id(10L).email("free2@example.com").build();
        when(userRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(user));
        when(entitlementService.getNumericLimit(10L, PlanFeatureKey.MONTHLY_DM.key()))
                .thenReturn(EntitlementResult.available(50L));
        when(userUsageRepo.reserveOne(10L, "2026-12", 50L)).thenReturn(1);

        DeliveryQuotaReservation pending = new DeliveryQuotaReservation();
        pending.setWebhookEventId(701L);
        pending.setLatestDeliveryId(801L);
        pending.setUserId(10L);
        pending.setUsageMonth("2026-12");
        pending.setStatus(QuotaReservationStatus.PENDING);

        when(reservationRepo.findByWebhookEventIdForUpdate(701L))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(pending));

        // Free plan: IG account exhausted -> rolls back user reservation
        when(subscriptionService.getCurrentActiveSubscription(10L)).thenReturn(Optional.of(
                UserSubscription.builder().id(1L).priceMinor(0L).status(SubscriptionStatus.ACTIVE).build()
        ));
        when(igUsageRepo.reserveOne("ig-shared", "2026-12", 50L)).thenReturn(0);
        when(userUsageRepo.releaseOne(10L, "2026-12")).thenReturn(1);

        var service = new UsageQuotaService(
                entitlementService, userUsageRepo, reservationRepo, userRepo, igUsageRepo, subscriptionService, fixedClock
        );

        assertEquals(
                QuotaReservationOutcome.QUOTA_EXHAUSTED,
                service.reserve(10L, 701L, 801L, PlanFeatureKey.MONTHLY_DM.key(), "ig-shared")
        );
        verify(userUsageRepo).releaseOne(10L, "2026-12");
        verify(reservationRepo).deletePendingByWebhookEventId(701L);

        // Paid plan: IG account cap is bypassed (ownership transfer / paid upgrade)
        DeliveryQuotaReservation pendingPaid = new DeliveryQuotaReservation();
        pendingPaid.setWebhookEventId(702L);
        pendingPaid.setLatestDeliveryId(802L);
        pendingPaid.setUserId(10L);
        pendingPaid.setUsageMonth("2026-12");
        pendingPaid.setStatus(QuotaReservationStatus.PENDING);

        when(reservationRepo.findByWebhookEventIdForUpdate(702L))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(pendingPaid));
        when(subscriptionService.getCurrentActiveSubscription(10L)).thenReturn(Optional.of(
                UserSubscription.builder().id(2L).priceMinor(99900L).status(SubscriptionStatus.ACTIVE).build()
        ));

        assertEquals(
                QuotaReservationOutcome.RESERVED,
                service.reserve(10L, 702L, 802L, PlanFeatureKey.MONTHLY_DM.key(), "ig-shared")
        );
        verify(igUsageRepo, org.mockito.Mockito.times(1)).reserveOne("ig-shared", "2026-12", 50L);

        // Terminal worker release preserves UNKNOWN and cannot release COMMITTED
        DeliveryQuotaReservation unknownRes = new DeliveryQuotaReservation();
        unknownRes.setWebhookEventId(703L);
        unknownRes.setStatus(QuotaReservationStatus.UNKNOWN);
        when(reservationRepo.findByWebhookEventIdForUpdate(703L)).thenReturn(Optional.of(unknownRes));
        assertEquals(QuotaReservationOutcome.UNKNOWN, service.releaseReservedForWebhookEvent(703L));

        DeliveryQuotaReservation committedRes = new DeliveryQuotaReservation();
        committedRes.setWebhookEventId(704L);
        committedRes.setStatus(QuotaReservationStatus.COMMITTED);
        when(reservationRepo.findByWebhookEventIdForUpdate(704L)).thenReturn(Optional.of(committedRes));
        assertEquals(QuotaReservationOutcome.ALREADY_COMMITTED, service.releaseReservedForWebhookEvent(704L));
    }
}
