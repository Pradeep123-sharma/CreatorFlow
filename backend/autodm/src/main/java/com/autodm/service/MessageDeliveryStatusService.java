
package com.autodm.service;

import com.autodm.dto.PrivateReplyResponse;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.repository.MessageDeliveryRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MessageDeliveryStatusService {

    private final MessageDeliveryRepository deliveryRepository;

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
}
