
package com.autodm.service;

import com.autodm.repository.MessageDeliveryRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MessageDeliveryReservationService {

    private final MessageDeliveryRepository deliveryRepository;

    private final PlatformTransactionManager transactionManager;

    public Optional<Long> reserveDelivery(
            Long eventId,
            Long ruleId,
            String igAccountId,
            String commentId,
            String expectedReplyMessage
    ) {

        validateId(eventId, "INVALID_EVENT_ID");

        validateId(ruleId, "INVALID_RULE_ID");

        validateInstagramId(
                igAccountId,
                "INVALID_INSTAGRAM_ACCOUNT_ID"
        );

        validateInstagramId(
                commentId,
                "INVALID_COMMENT_ID"
        );

        if (expectedReplyMessage == null ||
                expectedReplyMessage.isBlank()) {

            throw new IllegalArgumentException(
                    "INVALID_REPLY_MESSAGE"
            );
        }

        try {

            return newTransaction().execute(status -> {

                int inserted =
                        deliveryRepository.insertDelivery(
                                eventId,
                                ruleId,
                                expectedReplyMessage
                        );

                if (inserted == 0) {

                    return Optional.empty();
                }

                if (inserted != 1) {

                    throw new IllegalStateException(
                            "UNEXPECTED_DELIVERY_INSERT_COUNT"
                    );
                }

                var delivery = deliveryRepository
                        .findByIgAccountIdAndCommentId(
                                igAccountId,
                                commentId
                        )
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "RESERVED_DELIVERY_NOT_FOUND"
                                )
                        );

                if (delivery.getWebhookEvent() == null ||
                        !eventId.equals(
                                delivery.getWebhookEvent().getId()
                        ) ||
                        delivery.getAutomationRule() == null ||
                        !ruleId.equals(
                                delivery.getAutomationRule().getId()
                        ) ||
                        !expectedReplyMessage.equals(
                                delivery.getReplyMessage()
                        )) {

                    throw new IllegalStateException(
                            "RESERVED_DELIVERY_MISMATCH"
                    );
                }

                return Optional.of(delivery.getId());
            });

        } catch (DataIntegrityViolationException exception) {

            if (isDuplicateDelivery(exception)) {

                return Optional.empty();
            }

            throw new IllegalStateException(
                    "DELIVERY_RESERVATION_FAILED"
            );
        }
    }

    public boolean claimDelivery(Long deliveryId) {

        validateId(
                deliveryId,
                "INVALID_DELIVERY_ID"
        );

        Boolean claimed = newTransaction().execute(status -> {

            int updated =
                    deliveryRepository.claimPendingDelivery(
                            deliveryId
                    );

            if (updated > 1) {

                throw new IllegalStateException(
                        "UNEXPECTED_DELIVERY_CLAIM_COUNT"
                );
            }

            return updated == 1;
        });

        return Boolean.TRUE.equals(claimed);
    }

    private TransactionTemplate newTransaction() {

        TransactionTemplate template =
                new TransactionTemplate(transactionManager);

        template.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );

        return template;
    }

    private boolean isDuplicateDelivery(Throwable exception) {

        Throwable current = exception;

        while (current != null) {

            if (current instanceof SQLException sqlException) {

                String message = sqlException.getMessage();

                if (sqlException.getErrorCode() == 1062 &&
                        message != null &&
                        message.contains(
                                "uk_delivery_account_comment"
                        )) {

                    return true;
                }
            }

            current = current.getCause();
        }

        return false;
    }

    private void validateId(
            Long id,
            String errorCode
    ) {

        if (id == null || id <= 0) {

            throw new IllegalArgumentException(errorCode);
        }
    }

    private void validateInstagramId(
            String id,
            String errorCode
    ) {

        if (id == null ||
                !id.matches("[0-9]{1,100}")) {

            throw new IllegalArgumentException(errorCode);
        }
    }
}
