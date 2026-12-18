package com.autodm.service;

import com.autodm.config.PaymentProperties;
import com.autodm.dto.PaymentResponse;
import com.autodm.dto.PayuCallbackPayload;
import com.autodm.entity.PaymentEvent;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.SubscriptionPlan;
import com.autodm.entity.User;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.PaymentEventProcessingStatus;
import com.autodm.enums.PaymentEventVerificationStatus;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentProviderMode;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;
import com.autodm.gateway.PayUPaymentGateway;
import com.autodm.gateway.PayuHashGenerator;
import com.autodm.repository.PaymentEntitlementSnapshotRepository;
import com.autodm.repository.PaymentEventRepository;
import com.autodm.repository.PaymentTransactionRepository;
import com.autodm.repository.PlanEntitlementRepository;
import com.autodm.repository.SubscriptionPlanRepository;
import com.autodm.repository.UserRepository;
import com.autodm.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PayuWebhookAndReconciliationTest {

    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    private PaymentProperties properties;
    private PaymentTransactionRepository paymentRepository;
    private PaymentEventRepository eventRepository;
    private PaymentPersistenceService persistenceService;
    private MockRestServiceServer mockServer;
    private PayUPaymentGateway payuGateway;
    private PaymentService paymentService;
    private PaymentReconciliationService reconciliationService;

    @BeforeEach
    void setUp() {
        properties = new PaymentProperties();
        properties.setProvider(PaymentProviderMode.PAYU);
        properties.getPayu().setEnvironment(PayuEnvironment.TEST);
        properties.getPayu().setTestKey("test-key");
        properties.getPayu().setTestSalt("test-salt");
        properties.getPayu().setTestSuccessUrl("https://creatorflow.example/api/payments/payu/callback/success");
        properties.getPayu().setTestFailureUrl("https://creatorflow.example/api/payments/payu/callback/failure");
        properties.getPayu().setVerifyMaxAttempts(1);
        properties.getPayu().setVerifyRetryBackoff(Duration.ZERO);

        paymentRepository = mock(PaymentTransactionRepository.class);
        eventRepository = mock(PaymentEventRepository.class);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        persistenceService = new PaymentPersistenceService(
                mock(UserRepository.class),
                mock(UserSubscriptionRepository.class),
                mock(SubscriptionPlanRepository.class),
                mock(PlanEntitlementRepository.class),
                paymentRepository,
                mock(PaymentEntitlementSnapshotRepository.class),
                eventRepository,
                clock
        );

        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        payuGateway = new PayUPaymentGateway(builder.build(), properties.getPayu(), new ObjectMapper());
        paymentService = new PaymentService(properties, persistenceService, List.of(payuGateway), List.of());
        reconciliationService = new PaymentReconciliationService(
                properties, paymentRepository, persistenceService, List.of(payuGateway), clock
        );
    }

    @Test
    void processesValidWebhookIdempotentlyAndPreservesSucceededTransaction() {
        PaymentTransaction tx = payuTransaction("txn-1", 1299L, PaymentStatus.PENDING, NOW.minusSeconds(120));
        when(paymentRepository.findByMerchantTransactionId("txn-1")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByMerchantTransactionIdForUpdate("txn-1")).thenReturn(Optional.of(tx));
        when(eventRepository.findByProviderAndProviderEventId(PaymentProvider.PAYU, "payu-mih-1-success"))
                .thenReturn(Optional.empty());
        when(eventRepository.saveAndFlush(any(PaymentEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.saveAndFlush(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        mockVerify("txn-1", "12.99", "success");

        PayuCallbackPayload successPayload = signedPayload("txn-1", "12.99", "success", "mih-1");
        PaymentResponse response = paymentService.processPayuCallback(successPayload, "webhook");

        assertEquals(PaymentStatus.SUCCEEDED, response.status());
        assertEquals("mih-1", tx.getProviderTransactionReference());
        assertEquals(NOW, tx.getCompletedAt());

        // Duplicate event is idempotent
        mockServer.verify();
        mockServer.reset();
        PaymentEvent processedEvent = PaymentEvent.builder()
                .paymentTransaction(tx)
                .provider(PaymentProvider.PAYU)
                .providerEventId("payu-mih-1-success")
                .eventType("payu.webhook.succeeded")
                .processingStatus(PaymentEventProcessingStatus.PROCESSED)
                .verificationStatus(PaymentEventVerificationStatus.VERIFIED)
                .build();
        when(eventRepository.findByProviderAndProviderEventId(PaymentProvider.PAYU, "payu-mih-1-success"))
                .thenReturn(Optional.of(processedEvent));
        mockVerify("txn-1", "12.99", "success");

        PaymentResponse duplicate = paymentService.processPayuCallback(successPayload, "webhook");
        assertEquals(PaymentStatus.SUCCEEDED, duplicate.status());

        // Out-of-order failure event does NOT downgrade SUCCEEDED
        mockServer.verify();
        mockServer.reset();
        when(eventRepository.findByProviderAndProviderEventId(PaymentProvider.PAYU, "payu-mih-1-failure"))
                .thenReturn(Optional.empty());
        mockVerify("txn-1", "12.99", "failure");
        PayuCallbackPayload lateFailure = signedPayload("txn-1", "12.99", "failure", "mih-1");
        PaymentResponse preserved = paymentService.processPayuCallback(lateFailure, "callback.failure");
        assertEquals(PaymentStatus.SUCCEEDED, preserved.status());
        assertEquals(PaymentStatus.SUCCEEDED, tx.getStatus());
    }

    @Test
    void rejectsInvalidReverseHashAndAmountMismatchWithoutMutatingTransaction() {
        PaymentTransaction tx = payuTransaction("txn-2", 1299L, PaymentStatus.PENDING, NOW.minusSeconds(60));
        when(paymentRepository.findByMerchantTransactionId("txn-2")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByMerchantTransactionIdForUpdate("txn-2")).thenReturn(Optional.of(tx));
        when(eventRepository.findByProviderAndProviderEventId(any(), any())).thenReturn(Optional.empty());
        when(eventRepository.saveAndFlush(any(PaymentEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        PayuCallbackPayload badHash = new PayuCallbackPayload(
                "test-key", "txn-2", "12.99", "Plan", "Ava", "ava@example.test",
                "success", "bad-hash", "mih-2", "INR", null, null, null, null, null, null
        );
        ResponseStatusException forbidden = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.processPayuCallback(badHash, "webhook")
        );
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
        assertEquals(PaymentStatus.PENDING, tx.getStatus());

        PayuCallbackPayload wrongAmount = signedPayload("txn-2", "1.00", "success", "mih-2");
        ResponseStatusException badRequest = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.processPayuCallback(wrongAmount, "webhook")
        );
        assertEquals(HttpStatus.BAD_REQUEST, badRequest.getStatusCode());
        assertEquals(PaymentStatus.PENDING, tx.getStatus());
    }

    @Test
    void rejectsCallbackWhenPaymentsDisabledAndHandlesVerificationTimeout() {
        properties.setProvider(PaymentProviderMode.DISABLED);
        PayuCallbackPayload payload = signedPayload("txn-3", "12.99", "success", "mih-3");
        ResponseStatusException disabled = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.processPayuCallback(payload, "webhook")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, disabled.getStatusCode());

        properties.setProvider(PaymentProviderMode.PAYU);
        PaymentTransaction tx = payuTransaction("txn-3", 1299L, PaymentStatus.PENDING, NOW.minusSeconds(60));
        when(paymentRepository.findByMerchantTransactionId("txn-3")).thenReturn(Optional.of(tx));
        mockServer.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(req -> {
                    throw new ResourceAccessException("timeout");
                });

        ResponseStatusException timeout = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.processPayuCallback(payload, "webhook")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, timeout.getStatusCode());
        assertEquals(PaymentStatus.PENDING, tx.getStatus());
    }

    @Test
    void boundedReconciliationResolvesPendingTimesOutStaleAndSurvivesProviderTimeout() {
        properties.getReconciliation().setEnabled(true);
        properties.getReconciliation().setPendingTimeout(Duration.ofMinutes(30));

        PaymentTransaction toSucceed = payuTransaction("txn-ok", 1299L, PaymentStatus.PENDING, NOW.minusSeconds(300));
        PaymentTransaction toTimeout = payuTransaction("txn-old", 1299L, PaymentStatus.PENDING, NOW.minusSeconds(3600));
        PaymentTransaction toError = payuTransaction("txn-err", 1299L, PaymentStatus.PENDING, NOW.minusSeconds(300));

        when(paymentRepository.findReconciliationCandidates(eq(PaymentProvider.PAYU), any(), any(), any()))
                .thenReturn(List.of(toSucceed, toTimeout, toError));
        when(paymentRepository.findByMerchantTransactionIdForUpdate("txn-ok")).thenReturn(Optional.of(toSucceed));
        when(paymentRepository.findByMerchantTransactionIdForUpdate("txn-old")).thenReturn(Optional.of(toTimeout));
        when(eventRepository.findByProviderAndProviderEventId(any(), any())).thenReturn(Optional.empty());
        when(eventRepository.saveAndFlush(any(PaymentEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.saveAndFlush(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        mockVerify("txn-ok", "12.99", "success");
        mockVerify("txn-old", "12.99", "pending");
        mockServer.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(req -> {
                    throw new ResourceAccessException("timeout");
                });

        var summary = reconciliationService.reconcilePendingPayuPayments();

        assertEquals(3, summary.checked());
        assertEquals(1, summary.reconciled());
        assertEquals(1, summary.timedOut());
        assertEquals(1, summary.errors());
        assertEquals(PaymentStatus.SUCCEEDED, toSucceed.getStatus());
        assertEquals(PaymentStatus.PENDING, toTimeout.getStatus());
        assertEquals(PaymentStatus.PENDING, toError.getStatus());
    }

    @Test
    void retriesPayuVerificationWithBoundedBackoffOnTimeoutAndRecovers() {
        properties.getPayu().setVerifyMaxAttempts(3);
        properties.getPayu().setVerifyRetryBackoff(Duration.ofMillis(1));

        PaymentTransaction tx = payuTransaction("txn-retry", 1299L, PaymentStatus.PENDING, NOW.minusSeconds(60));
        when(paymentRepository.findByMerchantTransactionId("txn-retry")).thenReturn(Optional.of(tx));
        when(paymentRepository.findByMerchantTransactionIdForUpdate("txn-retry")).thenReturn(Optional.of(tx));
        when(eventRepository.findByProviderAndProviderEventId(PaymentProvider.PAYU, "payu-mih-retry-success"))
                .thenReturn(Optional.empty());
        when(eventRepository.saveAndFlush(any(PaymentEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.saveAndFlush(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        mockServer.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(req -> {
                    throw new ResourceAccessException("transient timeout 1");
                });
        mockServer.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(req -> {
                    throw new ResourceAccessException("transient timeout 2");
                });
        mockVerify("txn-retry", "12.99", "success");

        PayuCallbackPayload payload = signedPayload("txn-retry", "12.99", "success", "mih-retry");
        PaymentResponse response = paymentService.processPayuCallback(payload, "webhook");

        assertEquals(PaymentStatus.SUCCEEDED, response.status());
        mockServer.verify();
    }

    private void mockVerify(String txnid, String amount, String status) {
        mockServer.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"status\":1,\"transaction_details\":{\"" + txnid + "\":{\"txnid\":\"" + txnid
                                + "\",\"amt\":\"" + amount + "\",\"status\":\"" + status + "\"}}}",
                        MediaType.APPLICATION_JSON
                ));
    }

    private static PayuCallbackPayload signedPayload(String txnid, String amount, String status, String mihpayid) {
        String hash = PayuHashGenerator.paymentResponseHash(
                "test-salt", status, "", "", "", "", "",
                "ava@example.test", "Ava", "Plan", amount, txnid, "test-key", null
        );
        return new PayuCallbackPayload(
                "test-key", txnid, amount, "Plan", "Ava", "ava@example.test",
                status, hash, mihpayid, "INR", null, null, null, null, null, null
        );
    }

    private static PaymentTransaction payuTransaction(
            String txnid,
            long amountMinor,
            PaymentStatus status,
            Instant createdAt
    ) {
        return PaymentTransaction.builder()
                .id(10L)
                .merchantTransactionId(txnid)
                .idempotencyKey("idem-" + txnid)
                .user(User.builder().id(1L).email("ava@example.test").passwordHash("x").build())
                .plan(SubscriptionPlan.builder().id(2L).name("Plan").priceMinor(amountMinor).currency("INR")
                        .billingInterval(BillingInterval.MONTH).billingIntervalCount(1).published(true).build())
                .planNameSnapshot("Plan")
                .provider(PaymentProvider.PAYU)
                .payuEnvironment(PayuEnvironment.TEST)
                .amountMinor(amountMinor)
                .currency("INR")
                .priceMinorSnapshot(amountMinor)
                .currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH)
                .billingIntervalCountSnapshot(1)
                .status(status)
                .createdAt(createdAt)
                .build();
    }
}
