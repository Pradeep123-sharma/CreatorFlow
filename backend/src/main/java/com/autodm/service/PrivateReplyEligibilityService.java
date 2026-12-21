
package com.autodm.service;

import com.autodm.dto.PrivateReplyEligibilityResult;
import com.autodm.entity.InstagramWebhookEvent;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.InstagramWebhookEventRepository;
import com.autodm.repository.MessageDeliveryRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PrivateReplyEligibilityService {

    private static final Duration PRIVATE_REPLY_WINDOW =
            Duration.ofDays(7);

    private final MessageDeliveryRepository deliveryRepository;
    private final InstagramWebhookEventRepository eventRepository;

    @Transactional(readOnly = true)
    public PrivateReplyEligibilityResult evaluate(
            InstagramWebhookEvent event
    ) {

        if (event == null) {

            return reject("EVENT_REQUIRED");
        }

        if (event.getStatus() != WebhookEventStatus.PENDING) {

            return reject("EVENT_NOT_PENDING");
        }

        if (isBlank(event.getCommentId())) {

            return reject("COMMENT_ID_REQUIRED");
        }

        if (isBlank(event.getIgAccountId())) {

            return reject("INSTAGRAM_ACCOUNT_ID_REQUIRED");
        }

        if (isBlank(event.getCommenterId())) {

            return reject("COMMENTER_ID_REQUIRED");
        }

        var account = event.getInstagramAccount();

        if (account == null || event.getUser() == null
                || account.getUser() == null) {

            return reject("ACCOUNT_NOT_AVAILABLE");
        }

        if (!Objects.equals(
                event.getUser().getId(),
                account.getUser().getId()
        )) {

            return reject("ACCOUNT_OWNERSHIP_MISMATCH");
        }

        if (!Objects.equals(
                event.getIgAccountId(),
                account.getIgUserId()
        )) {

            return reject("INSTAGRAM_ACCOUNT_MISMATCH");
        }

        if (Objects.equals(
                event.getCommenterId(),
                account.getIgUserId()
        )) {

            return reject("SELF_COMMENT");
        }

        Instant now = Instant.now();

        if (account.getTokenExpiresAt() != null
                && !account.getTokenExpiresAt().isAfter(now)) {

            return reject("ACCESS_TOKEN_EXPIRED");
        }

        if (isBlank(account.getEncryptedAccessToken())) {

            return reject("ACCESS_TOKEN_NOT_AVAILABLE");
        }

        Long timestamp = event.getEventTimestamp();

        if (timestamp == null || timestamp <= 0) {

            return reject("EVENT_TIMESTAMP_REQUIRED");
        }

        Instant eventTime;

        try {

            eventTime = Instant.ofEpochSecond(timestamp);

        } catch (RuntimeException exception) {

            return reject("INVALID_EVENT_TIMESTAMP");
        }

        if (eventTime.isAfter(now)) {

            return reject("FUTURE_EVENT_TIMESTAMP");
        }

        if (!eventTime.isAfter(
                now.minus(StoryReply.isStory(event.getCommentId()) ? Duration.ofHours(24) : PRIVATE_REPLY_WINDOW)
        )) {

            return reject("PRIVATE_REPLY_WINDOW_EXPIRED");
        }

        boolean deliveryExists =
                deliveryRepository.existsByIgAccountIdAndCommentId(
                        event.getIgAccountId(),
                        event.getCommentId()
                );

        if (deliveryExists) {

            return reject("DELIVERY_ALREADY_EXISTS");
        }

        return PrivateReplyEligibilityResult.allowed();
    }

    private PrivateReplyEligibilityResult reject(
            String reason
    ) {

        return PrivateReplyEligibilityResult.rejected(reason);
    }

    private boolean isBlank(String value) {

        return value == null || value.isBlank();
    }


    @Transactional(readOnly = true)
    public PrivateReplyEligibilityResult evaluateById(
            Long eventId
    ) {

        if (eventId == null || eventId <= 0) {

            return PrivateReplyEligibilityResult.rejected(
                    "INVALID_EVENT_ID"
            );
        }

        return eventRepository.findById(eventId)
                .map(this::evaluate)
                .orElseGet(() ->
                        PrivateReplyEligibilityResult.rejected(
                                "EVENT_NOT_FOUND"
                        )
                );
    }

}
