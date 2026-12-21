package com.autodm.service;

import com.autodm.config.PaymentProperties;
import com.autodm.dto.PaymentGatewayRequest;
import com.autodm.entity.PaymentTransaction;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentProviderMode;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;
import com.autodm.gateway.PayUPaymentGateway;
import com.autodm.repository.PaymentTransactionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@Slf4j
public class PaymentReconciliationService {

    private static final List<PaymentStatus> RECONCILABLE_STATUSES =
            List.of(PaymentStatus.CREATED, PaymentStatus.PENDING);

    private final PaymentProperties properties;
    private final PaymentTransactionRepository paymentRepository;
    private final PaymentPersistenceService persistenceService;
    private final List<PayUPaymentGateway> payuGateways;
    private final SubscriptionService subscriptionService;
    private final Clock clock;

    public PaymentReconciliationService(
            PaymentProperties properties,
            PaymentTransactionRepository paymentRepository,
            PaymentPersistenceService persistenceService,
            List<PayUPaymentGateway> payuGateways,
            Clock clock
    ) {
        this(properties, paymentRepository, persistenceService, payuGateways, null, clock);
    }

    @Autowired
    public PaymentReconciliationService(
            PaymentProperties properties,
            PaymentTransactionRepository paymentRepository,
            PaymentPersistenceService persistenceService,
            List<PayUPaymentGateway> payuGateways,
            SubscriptionService subscriptionService,
            Clock clock
    ) {
        this.properties = properties;
        this.paymentRepository = paymentRepository;
        this.persistenceService = persistenceService;
        this.payuGateways = payuGateways;
        this.subscriptionService = subscriptionService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.payment.reconciliation.fixed-delay-ms:60000}")
    public void scheduledReconciliation() {
        if (!properties.getReconciliation().isEnabled()) {
            return;
        }
        if (properties.getProvider() == PaymentProviderMode.PAYU) {
            reconcilePendingPayuPayments();
        }
        if (properties.getProvider() != PaymentProviderMode.DISABLED) {
            reconcilePendingActivations();
        }
    }

    public ReconciliationSummary reconcilePendingPayuPayments() {
        if (properties.getProvider() != PaymentProviderMode.PAYU || payuGateways.isEmpty()) {
            return new ReconciliationSummary(0, 0, 0, 0);
        }
        PayUPaymentGateway gateway = payuGateways.get(0);
        var config = properties.getReconciliation();
        Instant now = clock.instant();
        Instant createdBefore = now.minus(config.getMinAge());
        Instant timeoutCutoff = now.minus(config.getPendingTimeout());

        List<PaymentTransaction> candidates = paymentRepository.findReconciliationCandidates(
                PaymentProvider.PAYU,
                RECONCILABLE_STATUSES,
                createdBefore,
                PageRequest.of(0, config.getBatchSize())
        );

        int checked = 0;
        int reconciled = 0;
        int timedOut = 0;
        int errors = 0;

        for (PaymentTransaction payment : candidates) {
            PayuEnvironment env = payment.getPayuEnvironment() != null
                    ? payment.getPayuEnvironment()
                    : properties.getPayu().getEnvironment();
            if (!gateway.isConfigured(env)) {
                continue;
            }
            checked++;
            try {
                PayUPaymentGateway.VerificationOutcome outcome = verifyDetailedWithRetry(
                        gateway,
                        new PaymentGatewayRequest(
                                payment.getMerchantTransactionId(),
                                payment.getAmountMinor(),
                                payment.getCurrency(),
                                payment.getStatus()
                        ),
                        env
                );
                PaymentStatus verifiedStatus = outcome.status();
                if (verifiedStatus == PaymentStatus.SUCCEEDED
                        || verifiedStatus == PaymentStatus.FAILED
                        || verifiedStatus == PaymentStatus.CANCELLED) {
                    PaymentTransaction updated = persistenceService.applyVerifiedPayuResult(
                            payment.getMerchantTransactionId(),
                            "reconcile-" + payment.getMerchantTransactionId() + "-" + verifiedStatus.name(),
                            "payment.reconcile." + verifiedStatus.name().toLowerCase(Locale.ROOT),
                            null,
                            verifiedStatus
                    );
                    if (updated.getStatus() == PaymentStatus.SUCCEEDED
                            && updated.getActivatedSubscription() == null
                            && subscriptionService != null) {
                        try {
                            subscriptionService.activateFromVerifiedPayment(
                                    updated.getId(),
                                    updated.getUser().getId()
                            );
                        } catch (ResponseStatusException exception) {
                            if (exception.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                                persistenceService.recordActivationConflict(
                                        updated.getId(),
                                        "subscription.activation.conflict"
                                );
                                log.error("Subscription activation conflict during reconciliation for txnid={}: {}",
                                        updated.getMerchantTransactionId(), exception.getReason());
                            } else {
                                log.warn("Deferred subscription activation during reconciliation for txnid={}: {}",
                                        updated.getMerchantTransactionId(), exception.getMessage());
                            }
                        } catch (RuntimeException exception) {
                            log.warn("Deferred subscription activation during reconciliation for txnid={}: {}",
                                    updated.getMerchantTransactionId(), exception.getMessage());
                        }
                    }
                    reconciled++;
                } else if (verifiedStatus == PaymentStatus.PENDING
                        && payment.getCreatedAt() != null
                        && payment.getCreatedAt().isBefore(timeoutCutoff)) {
                    if (!outcome.knownToGateway()) {
                        persistenceService.cancelPendingPayment(
                                payment.getUser().getEmail(),
                                payment.getMerchantTransactionId(),
                                "payment.expired.timeout"
                        );
                    }
                    // Never mark gateway-confirmed PENDING payments as CANCELLED on timeout; keep under reconciliation.
                    timedOut++;
                }
            } catch (RuntimeException exception) {
                errors++;
                log.warn("PayU payment reconciliation failed for txnid={}: {}",
                        payment.getMerchantTransactionId(), exception.getMessage());
            }
        }

        return new ReconciliationSummary(checked, reconciled, timedOut, errors);
    }

    public ActivationSummary reconcilePendingActivations() {
        if (subscriptionService == null || properties.getProvider() == PaymentProviderMode.DISABLED) {
            return new ActivationSummary(0, 0, 0);
        }
        List<PaymentTransaction> candidates = paymentRepository.findActivationCandidates(
                PaymentStatus.SUCCEEDED,
                PageRequest.of(0, properties.getReconciliation().getBatchSize())
        );

        int checked = 0;
        int activated = 0;
        int errors = 0;

        for (PaymentTransaction payment : candidates) {
            checked++;
            try {
                subscriptionService.activateFromVerifiedPayment(payment.getId(), payment.getUser().getId());
                activated++;
            } catch (ResponseStatusException exception) {
                errors++;
                if (exception.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                    persistenceService.recordActivationConflict(
                            payment.getId(),
                            "subscription.activation.conflict"
                    );
                    log.error("Subscription activation conflict for paymentId={}: {}",
                            payment.getId(), exception.getReason());
                } else {
                    log.warn("Pending subscription activation retry failed for paymentId={}: {}",
                            payment.getId(), exception.getMessage());
                }
            } catch (RuntimeException exception) {
                errors++;
                log.warn("Pending subscription activation retry failed for paymentId={}: {}",
                        payment.getId(), exception.getMessage());
            }
        }

        return new ActivationSummary(checked, activated, errors);
    }

    private PayUPaymentGateway.VerificationOutcome verifyDetailedWithRetry(
            PayUPaymentGateway gateway,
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
                PayUPaymentGateway.VerificationOutcome detailed = gateway.verifyDetailed(request, env);
                if (detailed != null) {
                    return detailed;
                }
                return new PayUPaymentGateway.VerificationOutcome(gateway.verify(request, env), false);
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

    public record ReconciliationSummary(int checked, int reconciled, int timedOut, int errors) {
    }

    public record ActivationSummary(int checked, int activated, int errors) {
    }
}
