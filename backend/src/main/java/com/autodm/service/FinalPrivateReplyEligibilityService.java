
package com.autodm.service;

import com.autodm.dto.InstagramCommentResponse;
import com.autodm.dto.PrivateReplyEligibilityResult;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class FinalPrivateReplyEligibilityService {

    private static final Duration PRIVATE_REPLY_WINDOW =
            Duration.ofDays(7);

    private final InstagramCommentVerificationClient
            verificationClient;

    public PrivateReplyEligibilityResult evaluate(
            String igAccountId,
            String commentId,
            String mediaId,
            String commenterId,
            String accessToken
    ) {

        if (isInvalidId(igAccountId)) {

            return reject("INVALID_INSTAGRAM_ACCOUNT_ID");
        }

        if (isInvalidId(commentId)) {

            return reject("INVALID_COMMENT_ID");
        }

        if (isInvalidId(mediaId)) {

            return reject("INVALID_MEDIA_ID");
        }

        if (isInvalidId(commenterId)) {

            return reject("INVALID_COMMENTER_ID");
        }

        if (accessToken == null ||
                accessToken.isBlank()) {

            return reject("ACCESS_TOKEN_REQUIRED");
        }

        if (igAccountId.equals(commenterId)) {

            return reject("SELF_COMMENT");
        }

        InstagramCommentResponse comment;

        Instant creationTime;

        try {

            comment = verificationClient.fetchComment(
                    commentId,
                    accessToken
            );

            creationTime =
                    verificationClient.extractCreationTime(
                            comment
                    );

        } catch (RuntimeException exception) {
            String message = exception.getMessage();
            if (message != null && ("COMMENT_HTTP_429".equals(message) || message.matches("COMMENT_HTTP_5[0-9]{2}"))) {
                return reject(message);
            }
            return reject(
                    "META_COMMENT_VERIFICATION_FAILED"
            );
        }

        if (comment == null) {

            return reject("COMMENT_RESPONSE_REQUIRED");
        }

        if (!commentId.equals(comment.id())) {

            return reject("COMMENT_ID_MISMATCH");
        }

        if (comment.media() == null ||
                !mediaId.equals(comment.media().id())) {

            return reject("COMMENT_MEDIA_MISMATCH");
        }

        if (comment.from() == null ||
                !commenterId.equals(comment.from().id())) {

            return reject("COMMENT_AUTHOR_MISMATCH");
        }

        if (igAccountId.equals(comment.from().id())) {

            return reject("SELF_COMMENT");
        }

        if (creationTime == null) {

            return reject("COMMENT_TIMESTAMP_REQUIRED");
        }

        Instant now = Instant.now();

        if (creationTime.isAfter(now)) {

            return reject("FUTURE_COMMENT_TIMESTAMP");
        }

        Instant earliestAllowedTime =
                now.minus(PRIVATE_REPLY_WINDOW);

        if (!creationTime.isAfter(earliestAllowedTime)) {

            return reject(
                    "PRIVATE_REPLY_WINDOW_EXPIRED"
            );
        }

        return PrivateReplyEligibilityResult.allowed();
    }

    private boolean isInvalidId(String id) {

        return id == null ||
                !id.matches("[0-9]{1,100}");
    }

    private PrivateReplyEligibilityResult reject(
            String reason
    ) {

        return PrivateReplyEligibilityResult.rejected(
                reason
        );
    }
}
