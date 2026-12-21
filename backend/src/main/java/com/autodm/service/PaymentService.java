package com.autodm.service;

import com.autodm.config.PaymentProperties;
import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.CheckoutResult;
import com.autodm.dto.PagedResponse;
import com.autodm.dto.PaymentGatewayInitiation;
import com.autodm.dto.PaymentGatewayRequest;
import com.autodm.dto.PaymentResponse;
import com.autodm.dto.PayuCallbackPayload;
import com.autodm.entity.PaymentTransaction;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentProviderMode;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;
import com.autodm.gateway.MockPaymentGateway;
import com.autodm.gateway.PayUPaymentGateway;
import com.autodm.gateway.PayuHashGenerator;
import com.autodm.gateway.PaymentGateway;
import com.autodm.gateway.UnsupportedPaymentRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@Slf4j
public class PaymentService {

    private final PaymentProperties properties;
    private final PaymentPersistenceService persistenceService;
    private final List<PaymentGateway> gateways;
    private final List<MockPaymentGateway> mockGateways;
    private final SubscriptionService subscriptionService;

    public PaymentService(
            PaymentProperties properties,
            PaymentPersistenceService persistenceService,
            List<PaymentGateway> gateways,
            List<MockPaymentGateway> mockGateways
    ) {
        this(properties, persistenceService, gateways, mockGateways, null);
    }

    @Autowired
    public PaymentService(
            PaymentProperties properties,
            PaymentPersistenceService persistenceService,
            List<PaymentGateway> gateways,
            List<MockPaymentGateway> mockGateways,
            SubscriptionService subscriptionService
    ) {
        this.properties = properties;
        this.persistenceService = persistenceService;
        this.gateways = gateways;
        this.mockGateways = mockGateways;
        this.subscriptionService = subscriptionService;
    }

    public CheckoutResult createCheckout(String userEmail, CheckoutRequest request) {
        PaymentGateway gateway = requireConfiguredGateway();
        PaymentProvider provider = gateway.provider();
        persistenceService.findLatestOpenPayment(userEmail)
                .ifPresent(open -> reconcileOrExpireOpenPayment(userEmail, open));

        PaymentPersistenceService.CheckoutRecord checkout;
        try {
            checkout = persistenceService.createCheckout(userEmail, request, gateway);
        } catch (UnsupportedPaymentRequestException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }

        PaymentTransaction payment = checkout.payment();
        if (payment.getAmountMinor() == 0L) {
            if (payment.getStatus() == PaymentStatus.CREATED || payment.getStatus() == PaymentStatus.PENDING) {
                payment = persistenceService.markFreeCheckoutSucceeded(payment.getId());
            }
            payment = activateSubscriptionSafely(payment);
            return new CheckoutResult(persistenceService.toResponse(payment, null), checkout.created());
        }

        PaymentGatewayInitiation initiation = null;
        if (payment.getStatus() == PaymentStatus.CREATED) {
            try {
                initiation = gateway.initiate(toGatewayRequest(payment, request, userEmail));
                payment = persistenceService.markInitiated(
                        payment.getId(),
                        initiation.providerTransactionReference()
                );
            } catch (RuntimeException exception) {
                persistenceService.markInitiationFailed(payment.getId(), "payment.initiation_failed");
                throw exception;
            }
        } else if (provider == PaymentProvider.PAYU && payment.getStatus() == PaymentStatus.PENDING) {
            initiation = gateway.initiate(toGatewayRequest(payment, request, userEmail));
        }
        return new CheckoutResult(persistenceService.toResponse(payment, initiation), checkout.created());
    }

    public Optional<PaymentResponse> getPendingCheckout(String userEmail) {
        return persistenceService.findLatestOpenPayment(userEmail)
                .flatMap(open -> reconcileOrExpireOpenPaymentWithCapability(userEmail, open))
                .map(resolved -> persistenceService.toResponse(resolved.payment(), resolved.cancellable()));
    }

    public PagedResponse<PaymentResponse> getPaymentHistory(String userEmail, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        Page<PaymentResponse> result = persistenceService
                .findPaymentHistory(userEmail, PageRequest.of(safePage, safeSize))
                .map(persistenceService::toResponse);
        return new PagedResponse<>(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }

    public PaymentResponse cancelPendingCheckout(String userEmail, String merchantTransactionId) {
        PaymentTransaction payment = persistenceService.findPayment(userEmail, merchantTransactionId);
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Completed payments cannot be cancelled");
        }
        if (payment.getStatus() == PaymentStatus.FAILED || payment.getStatus() == PaymentStatus.CANCELLED) {
            return persistenceService.toResponse(payment);
        }

        if (payment.getProvider() == PaymentProvider.PAYU && payment.getStatus() == PaymentStatus.PENDING) {
            PaymentGateway gateway = gatewayFor(PaymentProvider.PAYU);
            if (!(gateway instanceof PayUPaymentGateway payuGateway)) {
                throw unavailable("Configured payment provider is unavailable");
            }
            PayuEnvironment env = resolvePayuEnvironment(payment);
            if (!payuGateway.isConfigured(env)) {
                throw unavailable("Configured payment provider is unavailable");
            }
            PayUPaymentGateway.VerificationOutcome outcome;
            try {
                outcome = verifyDetailedWithRetry(payuGateway, toGatewayRequest(payment), env);
            } catch (IllegalStateException exception) {
                throw unavailable("Unable to verify payment status with gateway before cancellation");
            }
            PaymentStatus verifiedStatus = outcome.status();
            if (verifiedStatus == PaymentStatus.SUCCEEDED) {
                PaymentTransaction reconciled = persistenceService.applyVerifiedPayuResult(
                        payment.getMerchantTransactionId(),
                        "cancel-reconcile-" + payment.getMerchantTransactionId() + "-" + verifiedStatus.name(),
                        "payment.reconcile." + verifiedStatus.name().toLowerCase(Locale.ROOT),
                        null,
                        verifiedStatus
                );
                activateSubscriptionSafely(reconciled);
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment has already succeeded");
            }
            if (verifiedStatus == PaymentStatus.FAILED || verifiedStatus == PaymentStatus.CANCELLED) {
                PaymentTransaction reconciled = persistenceService.applyVerifiedPayuResult(
                        payment.getMerchantTransactionId(),
                        "cancel-reconcile-" + payment.getMerchantTransactionId() + "-" + verifiedStatus.name(),
                        "payment.reconcile." + verifiedStatus.name().toLowerCase(Locale.ROOT),
                        null,
                        verifiedStatus
                );
                return persistenceService.toResponse(reconciled);
            }
            if (outcome.knownToGateway()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Payment is pending confirmation with the gateway and cannot be cancelled"
                );
            }
            PaymentTransaction locallyCancelled = persistenceService.cancelPendingPayment(
                    userEmail,
                    merchantTransactionId,
                    "payment.cancelled.local"
            );
            return persistenceService.toResponse(locallyCancelled, false);
        }

        PaymentTransaction cancelled = persistenceService.cancelPendingPayment(
                userEmail,
                merchantTransactionId,
                "payment.cancelled.user"
        );
        return persistenceService.toResponse(cancelled);
    }

    private Optional<PaymentTransaction> reconcileOrExpireOpenPayment(String userEmail, PaymentTransaction open) {
        return reconcileOrExpireOpenPaymentWithCapability(userEmail, open).map(OpenPaymentStatus::payment);
    }

    private Optional<OpenPaymentStatus> reconcileOrExpireOpenPaymentWithCapability(
            String userEmail,
            PaymentTransaction open
    ) {
        if (open.getStatus() != PaymentStatus.CREATED && open.getStatus() != PaymentStatus.PENDING) {
            return Optional.empty();
        }

        boolean isStale = isPaymentStale(open);

        if (open.getProvider() == PaymentProvider.PAYU
                && (open.getStatus() == PaymentStatus.PENDING || open.getProviderTransactionReference() != null)) {
            PaymentGateway gateway = gatewayFor(PaymentProvider.PAYU);
            if (gateway instanceof PayUPaymentGateway payuGateway) {
                PayuEnvironment env = resolvePayuEnvironment(open);
                if (payuGateway.isConfigured(env)) {
                    try {
                        PayUPaymentGateway.VerificationOutcome outcome =
                                verifyDetailedWithRetry(payuGateway, toGatewayRequest(open), env);
                        PaymentStatus verifiedStatus = outcome.status();
                        if (verifiedStatus == PaymentStatus.SUCCEEDED
                                || verifiedStatus == PaymentStatus.FAILED
                                || verifiedStatus == PaymentStatus.CANCELLED) {
                            PaymentTransaction reconciled = persistenceService.applyVerifiedPayuResult(
                                    open.getMerchantTransactionId(),
                                    "pending-reconcile-" + open.getMerchantTransactionId() + "-" + verifiedStatus.name(),
                                    "payment.reconcile." + verifiedStatus.name().toLowerCase(Locale.ROOT),
                                    null,
                                    verifiedStatus
                            );
                            activateSubscriptionSafely(reconciled);
                            return Optional.empty();
                        }
                        if (!outcome.knownToGateway() && isStale) {
                            persistenceService.cancelPendingPayment(
                                    userEmail,
                                    open.getMerchantTransactionId(),
                                    "payment.expired.timeout"
                            );
                            return Optional.empty();
                        }
                        return Optional.of(new OpenPaymentStatus(open, !outcome.knownToGateway()));
                    } catch (IllegalStateException exception) {
                        log.warn("PayU verification unavailable for pending payment {}: {}",
                                open.getMerchantTransactionId(), exception.getMessage());
                    }
                }
            }
            // Verification unavailable: keep pending and disallow unsafe cancellation until verified.
            return Optional.of(new OpenPaymentStatus(open, false));
        }

        if (isStale) {
            persistenceService.cancelPendingPayment(
                    userEmail,
                    open.getMerchantTransactionId(),
                    "payment.expired.timeout"
            );
            return Optional.empty();
        }
        return Optional.of(new OpenPaymentStatus(open, true));
    }

    private boolean isPaymentStale(PaymentTransaction payment) {
        Duration timeout = properties.getReconciliation() != null
                ? properties.getReconciliation().getPendingTimeout()
                : Duration.ofMinutes(30);
        return payment.getCreatedAt() != null
                && payment.getCreatedAt().plus(timeout).isBefore(Instant.now());
    }

    private record OpenPaymentStatus(PaymentTransaction payment, boolean cancellable) {
    }

    public PaymentResponse getPaymentStatus(String userEmail, String merchantTransactionId) {
        PaymentTransaction payment = persistenceService.findPayment(userEmail, merchantTransactionId);
        if (payment.getAmountMinor() == 0L) {
            if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
                payment = activateSubscriptionSafely(payment);
            }
            return persistenceService.toResponse(payment);
        }
        PaymentGateway gateway = gatewayFor(payment.getProvider());
        if (payment.getProvider() == PaymentProvider.PAYU) {
            if (!(gateway instanceof PayUPaymentGateway payuGateway)) {
                throw unavailable("Configured payment provider is unavailable");
            }
            PayuEnvironment env = resolvePayuEnvironment(payment);
            if (!payuGateway.isConfigured(env)) {
                throw unavailable("Configured payment provider is unavailable");
            }
            PayUPaymentGateway.VerificationOutcome outcome;
            try {
                outcome = verifyDetailedWithRetry(payuGateway, toGatewayRequest(payment), env);
            } catch (IllegalStateException exception) {
                throw unavailable("PayU server-side verification is temporarily unavailable");
            }
            PaymentStatus verifiedStatus = outcome.status();
            if (verifiedStatus != payment.getStatus()) {
                if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
                    payment = activateSubscriptionSafely(payment);
                    return persistenceService.toResponse(payment, false);
                }
                if ((payment.getStatus() == PaymentStatus.CREATED
                        || payment.getStatus() == PaymentStatus.PENDING
                        || (verifiedStatus == PaymentStatus.SUCCEEDED
                        && (payment.getStatus() == PaymentStatus.FAILED || payment.getStatus() == PaymentStatus.CANCELLED)))
                        && (verifiedStatus == PaymentStatus.SUCCEEDED
                        || verifiedStatus == PaymentStatus.FAILED
                        || verifiedStatus == PaymentStatus.CANCELLED)) {
                    PaymentTransaction reconciled = persistenceService.applyVerifiedPayuResult(
                            payment.getMerchantTransactionId(),
                            "status-reconcile-" + payment.getMerchantTransactionId() + "-" + verifiedStatus.name(),
                            "payment.reconcile." + verifiedStatus.name().toLowerCase(Locale.ROOT),
                            null,
                            verifiedStatus
                    );
                    reconciled = activateSubscriptionSafely(reconciled);
                    return persistenceService.toResponse(reconciled, false);
                }
                throw unavailable("Verified payment state requires reconciliation");
            }
            if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
                payment = activateSubscriptionSafely(payment);
                return persistenceService.toResponse(payment, false);
            }
            if (!outcome.knownToGateway()
                    && (payment.getStatus() == PaymentStatus.CREATED || payment.getStatus() == PaymentStatus.PENDING)
                    && isPaymentStale(payment)) {
                PaymentTransaction expired = persistenceService.cancelPendingPayment(
                        userEmail,
                        merchantTransactionId,
                        "payment.expired.timeout"
                );
                return persistenceService.toResponse(expired, false);
            }
            boolean cancellable = payment.getStatus() == PaymentStatus.CREATED
                    || (payment.getStatus() == PaymentStatus.PENDING && !outcome.knownToGateway());
            return persistenceService.toResponse(payment, cancellable);
        }
        if (gateway != null) {
            PaymentStatus verifiedStatus = gateway.verify(toGatewayRequest(payment));
            if (verifiedStatus != payment.getStatus()) {
                throw unavailable("Verified payment state requires reconciliation");
            }
        }
        return persistenceService.toResponse(payment);
    }

    public PaymentResponse processPayuCallback(PayuCallbackPayload payload, String source) {
        if (properties.getProvider() != PaymentProviderMode.PAYU) {
            throw unavailable("PayU payments are disabled");
        }
        if (!(gatewayFor(PaymentProvider.PAYU) instanceof PayUPaymentGateway payuGateway)) {
            throw unavailable("Configured payment provider is unavailable");
        }
        if (payload == null
                || isBlank(payload.txnid())
                || isBlank(payload.key())
                || isBlank(payload.amount())
                || isBlank(payload.status())
                || isBlank(payload.hash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing required PayU callback fields");
        }

        String txnid = payload.txnid().trim();
        PaymentTransaction payment = persistenceService.findPaymentByMerchantTransactionId(txnid);
        if (payment.getProvider() != PaymentProvider.PAYU) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Transaction does not belong to PayU");
        }

        PayuEnvironment env = resolvePayuEnvironment(payment);
        if (!payuGateway.isConfigured(env)) {
            throw unavailable("Configured payment provider is unavailable");
        }

        String providerEventId = buildPayuEventId(payload, txnid);
        if (!payuGateway.matchesMerchantKey(payload.key(), env)
                || !payuGateway.isValidReverseHash(payload, env)) {
            persistenceService.recordRejectedPayuEvent(txnid, providerEventId, "payu." + source + ".invalid_signature");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid PayU callback signature");
        }

        if (!matchesAmountAndCurrency(payload, payment)) {
            persistenceService.recordRejectedPayuEvent(txnid, providerEventId, "payu." + source + ".amount_mismatch");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PayU callback amount or currency mismatch");
        }

        PaymentStatus verifiedStatus;
        try {
            verifiedStatus = verifyWithRetry(payuGateway, toGatewayRequest(payment), env);
        } catch (IllegalStateException exception) {
            throw unavailable("PayU server-side verification failed");
        }

        PaymentTransaction updated = persistenceService.applyVerifiedPayuResult(
                txnid,
                providerEventId,
                "payu." + source + "." + verifiedStatus.name().toLowerCase(Locale.ROOT),
                payload.mihpayid(),
                verifiedStatus
        );
        updated = activateSubscriptionSafely(updated);
        return persistenceService.toResponse(updated);
    }

    public PaymentResponse simulateSuccess(String userEmail, String merchantTransactionId) {
        MockPaymentGateway gateway = requireMockGateway();
        PaymentTransaction payment = persistenceService.applyMockResult(
                userEmail,
                merchantTransactionId,
                gateway.simulateSuccess()
        );
        payment = activateSubscriptionSafely(payment);
        return persistenceService.toResponse(payment);
    }

    public PaymentResponse simulateFailure(String userEmail, String merchantTransactionId) {
        MockPaymentGateway gateway = requireMockGateway();
        return simulate(userEmail, merchantTransactionId, gateway.simulateFailure());
    }

    public PaymentResponse simulateCancellation(String userEmail, String merchantTransactionId) {
        MockPaymentGateway gateway = requireMockGateway();
        return simulate(userEmail, merchantTransactionId, gateway.cancel(
                new PaymentGatewayRequest(merchantTransactionId, null, null, PaymentStatus.PENDING)
        ));
    }

    private PaymentResponse simulate(
            String userEmail,
            String merchantTransactionId,
            PaymentStatus targetStatus
    ) {
        PaymentTransaction payment = persistenceService.applyMockResult(
                userEmail,
                merchantTransactionId,
                targetStatus
        );
        return persistenceService.toResponse(payment);
    }

    private PaymentGateway requireConfiguredGateway() {
        PaymentProviderMode mode = properties.getProvider();
        if (mode == PaymentProviderMode.DISABLED) {
            throw unavailable("Payments are disabled");
        }
        PaymentProvider expectedProvider = toProvider(mode);
        return gateways.stream()
                .filter(gateway -> gateway.provider() == expectedProvider)
                .filter(PaymentGateway::isConfigured)
                .findFirst()
                .orElseThrow(() -> unavailable("Configured payment provider is unavailable"));
    }

    private PaymentGateway gatewayFor(PaymentProvider provider) {
        return gateways.stream()
                .filter(gateway -> gateway.provider() == provider)
                .findFirst()
                .orElse(null);
    }

    private MockPaymentGateway requireMockGateway() {
        if (properties.getProvider() != PaymentProviderMode.MOCK || !properties.isMockEnabled()) {
            throw unavailable("Mock payments are not enabled");
        }
        return mockGateways.stream()
                .findFirst()
                .orElseThrow(() -> unavailable("Mock payments are not available in this profile"));
    }

    private PaymentGatewayRequest toGatewayRequest(PaymentTransaction payment) {
        return new PaymentGatewayRequest(
                payment.getMerchantTransactionId(),
                payment.getAmountMinor(),
                payment.getCurrency(),
                payment.getStatus()
        );
    }

    private PaymentGatewayRequest toGatewayRequest(
            PaymentTransaction payment,
            CheckoutRequest checkoutRequest,
            String userEmail
    ) {
        return new PaymentGatewayRequest(
                payment.getMerchantTransactionId(),
                payment.getAmountMinor(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getPlanNameSnapshot(),
                checkoutRequest.firstName(),
                userEmail,
                checkoutRequest.phone()
        );
    }

    private PaymentProvider toProvider(PaymentProviderMode mode) {
        return switch (mode) {
            case MOCK -> PaymentProvider.MOCK;
            case PAYU -> PaymentProvider.PAYU;
            case DISABLED -> throw unavailable("Payments are disabled");
        };
    }

    private PaymentTransaction activateSubscriptionSafely(PaymentTransaction payment) {
        if (subscriptionService == null
                || payment == null
                || payment.getStatus() != PaymentStatus.SUCCEEDED
                || payment.getActivatedSubscription() != null) {
            return payment;
        }
        try {
            subscriptionService.activateFromVerifiedPayment(payment.getId(), payment.getUser().getId());
        } catch (ResponseStatusException exception) {
            if (exception.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                persistenceService.recordActivationConflict(
                        payment.getId(),
                        "subscription.activation.conflict"
                );
                log.error("Subscription activation conflict for paymentId={}: {}",
                        payment.getId(), exception.getReason());
            } else {
                log.warn("Subscription activation deferred for paymentId={}: {}",
                        payment.getId(), exception.getMessage());
            }
        } catch (RuntimeException exception) {
            log.warn("Subscription activation deferred for paymentId={}: {}",
                    payment.getId(), exception.getMessage());
        }
        try {
            PaymentTransaction refreshed = persistenceService.findPaymentByMerchantTransactionId(payment.getMerchantTransactionId());
            return refreshed != null ? refreshed : payment;
        } catch (RuntimeException exception) {
            return payment;
        }
    }

    private PaymentStatus verifyWithRetry(
            PayUPaymentGateway payuGateway,
            PaymentGatewayRequest request,
            PayuEnvironment env
    ) {
        return verifyDetailedWithRetry(payuGateway, request, env).status();
    }

    private PayUPaymentGateway.VerificationOutcome verifyDetailedWithRetry(
            PayUPaymentGateway payuGateway,
            PaymentGatewayRequest request,
            PayuEnvironment env
    ) {
        int maxAttempts = properties.getPayu() == null
                ? 1
                : Math.max(1, Math.min(properties.getPayu().getVerifyMaxAttempts(), 5));
        long backoffMs = properties.getPayu() == null || properties.getPayu().getVerifyRetryBackoff() == null
                ? 0L
                : Math.max(0L, properties.getPayu().getVerifyRetryBackoff().toMillis());
        IllegalStateException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                PayUPaymentGateway.VerificationOutcome detailed = payuGateway.verifyDetailed(request, env);
                if (detailed != null) {
                    return detailed;
                }
                PaymentStatus status = payuGateway.verify(request, env);
                return new PayUPaymentGateway.VerificationOutcome(status, false);
            } catch (IllegalStateException exception) {
                lastFailure = exception;
                if (attempt >= maxAttempts) {
                    break;
                }
                if (backoffMs > 0L) {
                    try {
                        Thread.sleep(backoffMs * (1L << (attempt - 1)));
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw lastFailure;
                    }
                }
            }
        }
        throw lastFailure;
    }

    private ResponseStatusException unavailable(String message) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    private PayuEnvironment resolvePayuEnvironment(PaymentTransaction payment) {
        return payment.getPayuEnvironment() != null
                ? payment.getPayuEnvironment()
                : properties.getPayu().getEnvironment();
    }

    private static String buildPayuEventId(PayuCallbackPayload payload, String txnid) {
        String normalizedStatus = payload.status().trim().toLowerCase(Locale.ROOT);
        if (!isBlank(payload.mihpayid())) {
            return "payu-" + payload.mihpayid().trim() + "-" + normalizedStatus;
        }
        return "payu-" + txnid + "-" + normalizedStatus + "-"
                + PayuHashGenerator.sha256(payload.hash()).substring(0, 16);
    }

    private static boolean matchesAmountAndCurrency(PayuCallbackPayload payload, PaymentTransaction payment) {
        if (!isBlank(payload.currency()) && !payment.getCurrency().equalsIgnoreCase(payload.currency().trim())) {
            return false;
        }
        try {
            BigDecimal callbackAmount = new BigDecimal(payload.amount().trim());
            BigDecimal expectedAmount = BigDecimal.valueOf(payment.getAmountMinor(), 2);
            return callbackAmount.compareTo(expectedAmount) == 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
