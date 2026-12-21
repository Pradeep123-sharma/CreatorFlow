package com.autodm.service;

import com.autodm.config.PaymentProperties;
import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.PaymentResponse;
import com.autodm.entity.PaymentTransaction;
import com.autodm.entity.User;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentProviderMode;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;
import com.autodm.gateway.PayUPaymentGateway;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentServiceTest {

    @Test
    void paymentConfigurationDefaultsToDisabled() {
        assertEquals(PaymentProviderMode.DISABLED, new PaymentProperties().getProvider());
        assertFalse(new PaymentProperties().isMockEnabled());
    }

    @Test
    void disabledProviderRejectsCheckoutWithoutFallingBackToMock() {
        PaymentProperties properties = new PaymentProperties();
        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(properties, persistenceService, List.of(), List.of());

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.createCheckout("creator@example.com", new CheckoutRequest(1L, "key-1"))
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void missingPayuImplementationDoesNotFallBackToMock() {
        PaymentProperties properties = new PaymentProperties();
        properties.setProvider(PaymentProviderMode.PAYU);
        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(properties, persistenceService, List.of(), List.of());

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.createCheckout("creator@example.com", new CheckoutRequest(1L, "key-1"))
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void incompletePayuConfigurationDoesNotPersistCheckoutOrFallBackToMock() {
        PaymentProperties properties = new PaymentProperties();
        properties.setProvider(PaymentProviderMode.PAYU);
        PayUPaymentGateway payuGateway =
                new PayUPaymentGateway(RestClient.create(), properties.getPayu(), new ObjectMapper());
        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(
                properties,
                persistenceService,
                List.of(payuGateway),
                List.of()
        );

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.createCheckout("creator@example.com", new CheckoutRequest(1L, "key-1"))
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void genuineRecentPayuPendingIsNonCancellableWhileUninitiatedAndStalePendingAreCancellable() {
        PaymentProperties properties = configuredPayuProperties();
        PayUPaymentGateway payuGateway = mock(PayUPaymentGateway.class);
        when(payuGateway.provider()).thenReturn(PaymentProvider.PAYU);
        when(payuGateway.isConfigured(PayuEnvironment.TEST)).thenReturn(true);

        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(
                properties,
                persistenceService,
                List.of(payuGateway),
                List.of()
        );

        PaymentTransaction recentKnown = payuPendingTx("txn-recent", Instant.now().minus(Duration.ofMinutes(2)));
        when(persistenceService.findPayment("creator@example.com", "txn-recent")).thenReturn(recentKnown);
        when(persistenceService.findLatestOpenPayment("creator@example.com")).thenReturn(Optional.of(recentKnown));
        when(persistenceService.toResponse(recentKnown, false)).thenReturn(sampleResponse("txn-recent", PaymentStatus.PENDING, false));
        when(payuGateway.verifyDetailed(any(), eq(PayuEnvironment.TEST)))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.PENDING, true));

        Optional<PaymentResponse> pendingResult = service.getPendingCheckout("creator@example.com");
        assertTrue(pendingResult.isPresent());
        assertFalse(pendingResult.get().cancellable());

        ResponseStatusException conflict = assertThrows(
                ResponseStatusException.class,
                () -> service.cancelPendingCheckout("creator@example.com", "txn-recent")
        );
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());

        // Uninitiated at gateway (knownToGateway = false) is cancellable locally
        when(payuGateway.verifyDetailed(any(), eq(PayuEnvironment.TEST)))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.PENDING, false));
        PaymentTransaction cancelledLocal = payuPendingTx("txn-recent", Instant.now());
        cancelledLocal.setStatus(PaymentStatus.CANCELLED);
        when(persistenceService.cancelPendingPayment("creator@example.com", "txn-recent", "payment.cancelled.local"))
                .thenReturn(cancelledLocal);
        when(persistenceService.toResponse(cancelledLocal, false))
                .thenReturn(sampleResponse("txn-recent", PaymentStatus.CANCELLED, false));

        PaymentResponse uninitiatedCancel = service.cancelPendingCheckout("creator@example.com", "txn-recent");
        assertEquals(PaymentStatus.CANCELLED, uninitiatedCancel.status());

        // Gateway-confirmed pending beyond timeout MUST remain pending under reconciliation and NOT be cancelled
        PaymentTransaction staleConfirmedPending = payuPendingTx("txn-stale-confirmed", Instant.now().minus(Duration.ofMinutes(45)));
        when(persistenceService.findPayment("creator@example.com", "txn-stale-confirmed")).thenReturn(staleConfirmedPending);
        when(persistenceService.findLatestOpenPayment("creator@example.com")).thenReturn(Optional.of(staleConfirmedPending));
        when(persistenceService.toResponse(staleConfirmedPending, false))
                .thenReturn(sampleResponse("txn-stale-confirmed", PaymentStatus.PENDING, false));
        when(payuGateway.verifyDetailed(any(), eq(PayuEnvironment.TEST)))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.PENDING, true));

        Optional<PaymentResponse> staleConfirmedOpen = service.getPendingCheckout("creator@example.com");
        assertTrue(staleConfirmedOpen.isPresent());
        assertFalse(staleConfirmedOpen.get().cancellable());
        ResponseStatusException staleConflict = assertThrows(
                ResponseStatusException.class,
                () -> service.cancelPendingCheckout("creator@example.com", "txn-stale-confirmed")
        );
        assertEquals(HttpStatus.CONFLICT, staleConflict.getStatusCode());

        // Uninitiated checkout past timeout (knownToGateway = false) expires safely
        PaymentTransaction staleUninitiated = payuPendingTx("txn-stale-uninitiated", Instant.now().minus(Duration.ofMinutes(45)));
        when(persistenceService.findLatestOpenPayment("creator@example.com")).thenReturn(Optional.of(staleUninitiated));
        when(payuGateway.verifyDetailed(any(), eq(PayuEnvironment.TEST)))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.PENDING, false));
        assertTrue(service.getPendingCheckout("creator@example.com").isEmpty());
        verify(persistenceService).cancelPendingPayment("creator@example.com", "txn-stale-uninitiated", "payment.expired.timeout");
    }

    @Test
    void refreshStatusReconcilesFailedAndSucceededFromGateway() {
        PaymentProperties properties = configuredPayuProperties();
        PayUPaymentGateway payuGateway = mock(PayUPaymentGateway.class);
        when(payuGateway.provider()).thenReturn(PaymentProvider.PAYU);
        when(payuGateway.isConfigured(PayuEnvironment.TEST)).thenReturn(true);

        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(
                properties,
                persistenceService,
                List.of(payuGateway),
                List.of()
        );

        PaymentTransaction open = payuPendingTx("txn-refresh", Instant.now().minus(Duration.ofMinutes(1)));
        PaymentTransaction failed = payuPendingTx("txn-refresh", Instant.now().minus(Duration.ofMinutes(1)));
        failed.setStatus(PaymentStatus.FAILED);

        when(persistenceService.findPayment("creator@example.com", "txn-refresh")).thenReturn(open);
        when(payuGateway.verifyDetailed(any(), eq(PayuEnvironment.TEST)))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.FAILED, true));
        when(persistenceService.applyVerifiedPayuResult(
                eq("txn-refresh"),
                eq("status-reconcile-txn-refresh-FAILED"),
                eq("payment.reconcile.failed"),
                isNull(),
                eq(PaymentStatus.FAILED)
        )).thenReturn(failed);
        when(persistenceService.toResponse(failed, false))
                .thenReturn(sampleResponse("txn-refresh", PaymentStatus.FAILED, false));

        PaymentResponse refreshed = service.getPaymentStatus("creator@example.com", "txn-refresh");
        assertEquals(PaymentStatus.FAILED, refreshed.status());
        assertFalse(refreshed.cancellable());
    }

    @Test
    void cancelPendingCheckoutReconcilesTerminalGatewayCancellationAndAllowsPlanSwitch() {
        PaymentProperties properties = configuredPayuProperties();
        PayUPaymentGateway payuGateway = mock(PayUPaymentGateway.class);
        when(payuGateway.provider()).thenReturn(PaymentProvider.PAYU);
        when(payuGateway.isConfigured(PayuEnvironment.TEST)).thenReturn(true);

        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(
                properties,
                persistenceService,
                List.of(payuGateway),
                List.of()
        );

        PaymentTransaction open = payuPendingTx("txn-abandoned", Instant.now().minus(Duration.ofMinutes(10)));
        PaymentTransaction reconciledCancelled = payuPendingTx("txn-abandoned", Instant.now().minus(Duration.ofMinutes(10)));
        reconciledCancelled.setStatus(PaymentStatus.CANCELLED);

        when(persistenceService.findPayment("creator@example.com", "txn-abandoned")).thenReturn(open);
        when(payuGateway.verifyDetailed(any(), eq(PayuEnvironment.TEST)))
                .thenReturn(new PayUPaymentGateway.VerificationOutcome(PaymentStatus.CANCELLED, true));
        when(persistenceService.applyVerifiedPayuResult(
                eq("txn-abandoned"),
                eq("cancel-reconcile-txn-abandoned-CANCELLED"),
                eq("payment.reconcile.cancelled"),
                isNull(),
                eq(PaymentStatus.CANCELLED)
        )).thenReturn(reconciledCancelled);
        when(persistenceService.toResponse(reconciledCancelled))
                .thenReturn(sampleResponse("txn-abandoned", PaymentStatus.CANCELLED, false));

        PaymentResponse result = service.cancelPendingCheckout("creator@example.com", "txn-abandoned");
        assertEquals(PaymentStatus.CANCELLED, result.status());
        assertFalse(result.cancellable());
    }

    private static PaymentProperties configuredPayuProperties() {
        PaymentProperties properties = new PaymentProperties();
        properties.setProvider(PaymentProviderMode.PAYU);
        properties.getPayu().setEnvironment(PayuEnvironment.TEST);
        properties.getPayu().setTestKey("test-key");
        properties.getPayu().setTestSalt("test-salt");
        properties.getReconciliation().setPendingTimeout(Duration.ofMinutes(30));
        return properties;
    }

    private static PaymentTransaction payuPendingTx(String txnid, Instant createdAt) {
        return PaymentTransaction.builder()
                .id(1L)
                .merchantTransactionId(txnid)
                .idempotencyKey("idem-" + txnid)
                .user(User.builder().id(10L).email("creator@example.com").build())
                .provider(PaymentProvider.PAYU)
                .payuEnvironment(PayuEnvironment.TEST)
                .providerTransactionReference(txnid)
                .amountMinor(49900L)
                .currency("INR")
                .planNameSnapshot("Creator Quarterly")
                .priceMinorSnapshot(49900L)
                .currencySnapshot("INR")
                .billingIntervalSnapshot(BillingInterval.MONTH)
                .billingIntervalCountSnapshot(3)
                .status(PaymentStatus.PENDING)
                .createdAt(createdAt)
                .build();
    }

    private static PaymentResponse sampleResponse(String txnid, PaymentStatus status, boolean cancellable) {
        return new PaymentResponse(
                1L, txnid, PaymentProvider.PAYU, status, 49900L, "INR",
                "Creator Quarterly", 49900L, "INR", BillingInterval.MONTH, 3,
                Instant.now(), null, null, Map.of(), null, cancellable
        );
    }
}
