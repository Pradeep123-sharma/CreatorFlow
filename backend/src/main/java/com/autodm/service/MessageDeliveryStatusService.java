
package com.autodm.service;

import com.autodm.dto.PrivateReplyResponse;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.enums.QuotaReservationOutcome;
import com.autodm.repository.MessageDeliveryRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageDeliveryStatusService {

    private final MessageDeliveryRepository deliveryRepository;
    private final MonthlyDmUsageService monthlyDmUsageService;
    private final UsageQuotaService usageQuotaService;

    public MessageDeliveryStatusService(MessageDeliveryRepository deliveryRepository) {
        this(deliveryRepository, null, null);
    }

    public MessageDeliveryStatusService(
            MessageDeliveryRepository deliveryRepository,
            MonthlyDmUsageService monthlyDmUsageService
    ) {
        this(deliveryRepository, monthlyDmUsageService, null);
    }

    @Autowired
    public MessageDeliveryStatusService(
            MessageDeliveryRepository deliveryRepository,
            MonthlyDmUsageService monthlyDmUsageService,
            UsageQuotaService usageQuotaService
    ) {
        this.deliveryRepository = deliveryRepository;
        this.monthlyDmUsageService = monthlyDmUsageService;
        this.usageQuotaService = usageQuotaService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSent(
            Long deliveryId,
            PrivateReplyResponse response
    ) {

        validateDeliveryId(deliveryId);

        if (response == null) {

            throw new IllegalArgumentException(
                    "DELIVERY_RESPONSE_REQUIRED"
            );
        }

        validateValue(
                response.messageId(),
                255,
                "INVALID_META_MESSAGE_ID"
        );

        validateValue(
                response.recipientId(),
                100,
                "INVALID_META_RECIPIENT_ID"
        );

        int updated = deliveryRepository.markDeliverySent(
                deliveryId,
                response.messageId(),
                response.recipientId()
        );

        verifyUpdated(updated);
        commitQuotaReservation(deliveryId);
        if (monthlyDmUsageService != null) {
            monthlyDmUsageService.incrementForDelivery(deliveryId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markAwaitingFollow(
            Long deliveryId,
            PrivateReplyResponse response
    ) {
        validateDeliveryId(deliveryId);
        if (response == null) {
            throw new IllegalArgumentException("DELIVERY_RESPONSE_REQUIRED");
        }
        validateValue(response.messageId(), 255, "INVALID_META_MESSAGE_ID");
        validateValue(response.recipientId(), 100, "INVALID_META_RECIPIENT_ID");

        int updated = deliveryRepository.markDeliveryAwaitingFollow(
                deliveryId,
                response.messageId(),
                response.recipientId()
        );
        verifyUpdated(updated);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markUnlockedSent(
            Long deliveryId,
            PrivateReplyResponse response
    ) {
        validateDeliveryId(deliveryId);
        if (response == null) {
            throw new IllegalArgumentException("DELIVERY_RESPONSE_REQUIRED");
        }
        validateValue(response.messageId(), 255, "INVALID_META_MESSAGE_ID");
        validateValue(response.recipientId(), 100, "INVALID_META_RECIPIENT_ID");

        int updated = deliveryRepository.markAwaitingFollowSent(
                deliveryId,
                response.messageId(),
                response.recipientId()
        );
        verifyUpdated(updated);
        commitQuotaReservation(deliveryId);
        if (monthlyDmUsageService != null) {
            monthlyDmUsageService.incrementForDelivery(deliveryId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(
            Long deliveryId,
            String errorCode
    ) {

        markUnsuccessful(
                deliveryId,
                MessageDeliveryStatus.FAILED,
                errorCode
        );
        releaseQuotaReservation(deliveryId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markUnknown(
            Long deliveryId,
            String errorCode
    ) {

        markUnsuccessful(
                deliveryId,
                MessageDeliveryStatus.UNKNOWN,
                errorCode
        );
        preserveUnknownQuotaReservation(deliveryId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSkipped(
            Long deliveryId,
            String errorCode
    ) {

        markUnsuccessful(
                deliveryId,
                MessageDeliveryStatus.SKIPPED,
                errorCode
        );
        releaseQuotaReservation(deliveryId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void releaseRateLimited(Long deliveryId) {
        validateDeliveryId(deliveryId);
        int deleted = deliveryRepository.releaseRateLimitedDelivery(deliveryId);
        verifyUpdated(deleted);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void skipPending(
            Long deliveryId,
            String errorCode
    ) {

        validateDeliveryId(deliveryId);

        validateErrorCode(errorCode);

        int updated =
                deliveryRepository.skipPendingDelivery(
                        deliveryId,
                        errorCode
                );

        verifyUpdated(updated);
        releaseQuotaReservation(deliveryId);
    }

    private void markUnsuccessful(
            Long deliveryId,
            MessageDeliveryStatus status,
            String errorCode
    ) {

        validateDeliveryId(deliveryId);

        validateErrorCode(errorCode);

        int updated =
                deliveryRepository.markDeliveryUnsuccessful(
                        deliveryId,
                        status.name(),
                        errorCode
                );

        verifyUpdated(updated);
    }

    private void validateDeliveryId(Long deliveryId) {

        if (deliveryId == null || deliveryId <= 0) {

            throw new IllegalArgumentException(
                    "INVALID_DELIVERY_ID"
            );
        }
    }

    private void validateErrorCode(String errorCode) {

        if (errorCode == null ||
                !errorCode.matches("[A-Z0-9_]{1,100}")) {

            throw new IllegalArgumentException(
                    "INVALID_DELIVERY_ERROR_CODE"
            );
        }
    }

    private void validateValue(
            String value,
            int maxLength,
            String errorCode
    ) {

        if (value == null ||
                value.isBlank() ||
                value.length() > maxLength) {

            throw new IllegalArgumentException(errorCode);
        }
    }

    private void verifyUpdated(int updated) {

        if (updated != 1) {

            throw new IllegalStateException(
                    "DELIVERY_STATUS_TRANSITION_REJECTED"
            );
        }
    }

    private void commitQuotaReservation(Long deliveryId) {
        if (usageQuotaService == null) {
            return;
        }
        QuotaReservationOutcome outcome = usageQuotaService.commitForDelivery(deliveryId);
        if (outcome != QuotaReservationOutcome.COMMITTED
                && outcome != QuotaReservationOutcome.ALREADY_COMMITTED
                && outcome != QuotaReservationOutcome.RESERVATION_NOT_FOUND) {
            throw new IllegalStateException("Quota reservation could not be committed: " + outcome);
        }
    }

    private void releaseQuotaReservation(Long deliveryId) {
        if (usageQuotaService == null) {
            return;
        }
        QuotaReservationOutcome outcome = usageQuotaService.releaseForDelivery(deliveryId);
        if (outcome != QuotaReservationOutcome.RELEASED
                && outcome != QuotaReservationOutcome.ALREADY_RELEASED
                && outcome != QuotaReservationOutcome.ALREADY_COMMITTED
                && outcome != QuotaReservationOutcome.RESERVATION_NOT_FOUND) {
            throw new IllegalStateException("Quota reservation could not be released: " + outcome);
        }
    }

    private void preserveUnknownQuotaReservation(Long deliveryId) {
        if (usageQuotaService == null) {
            return;
        }
        QuotaReservationOutcome outcome = usageQuotaService.markUnknownForDelivery(deliveryId);
        if (outcome != QuotaReservationOutcome.UNKNOWN
                && outcome != QuotaReservationOutcome.RESERVATION_NOT_FOUND) {
            throw new IllegalStateException("Unknown delivery quota reservation could not be preserved: " + outcome);
        }
    }
}
