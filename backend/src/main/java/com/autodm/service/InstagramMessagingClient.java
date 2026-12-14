package com.autodm.service;

import com.autodm.dto.DmCardPayload;
import com.autodm.dto.PrivateReplyRequest;
import com.autodm.dto.PrivateReplyResponse;
import com.autodm.enums.FollowerCheckStatus;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

import java.util.Map;

@Slf4j
@Service
public class InstagramMessagingClient {

    private final RestClient restClient;

    private final String apiVersion;

    private final boolean messagingEnabled;

    public InstagramMessagingClient(

            @Qualifier("instagramMessagingRestClient")
            RestClient restClient,

            @Value("${meta.messaging.api-version}")
            String apiVersion,

            @Value("${meta.messaging.enabled:false}")
            boolean messagingEnabled
    ) {

        if (apiVersion == null ||
                !apiVersion.matches("v[0-9]+\\.[0-9]+")) {

            throw new IllegalArgumentException(
                    "Invalid Graph API version"
            );
        }

        this.restClient = restClient;
        this.apiVersion = apiVersion;
        this.messagingEnabled = messagingEnabled;
    }

    public boolean isMessagingEnabled() {
        return messagingEnabled;
    }

    public PrivateReplyRequest preparePrivateReply(
            String commentId,
            String replyMessage
    ) {
        return preparePrivateReply(commentId, replyMessage, null);
    }

    public PrivateReplyRequest preparePrivateReply(
            String commentId,
            String replyMessage,
            DmCardPayload dmCard
    ) {
        validateInstagramId(commentId, "Comment ID");
        return PrivateReplyRequest.of(commentId, replyMessage, dmCard);
    }

    public PrivateReplyResponse sendPrivateReply(
            String igAccountId,
            String commentId,
            String replyMessage,
            String accessToken
    ) {
        return sendPrivateReply(igAccountId, commentId, replyMessage, null, accessToken);
    }

    public PrivateReplyResponse sendPrivateReply(
            String igAccountId,
            String commentId,
            String replyMessage,
            DmCardPayload dmCard,
            String accessToken
    ) {
        PrivateReplyRequest request = preparePrivateReply(commentId, replyMessage, dmCard);
        return dispatchMessage(igAccountId, request, accessToken);
    }

    public PrivateReplyResponse sendDirectMessage(
            String igAccountId,
            String recipientId,
            String replyMessage,
            DmCardPayload dmCard,
            String accessToken
    ) {
        validateInstagramId(recipientId, "Recipient ID");
        PrivateReplyRequest request = PrivateReplyRequest.ofUser(recipientId, replyMessage, dmCard);
        return dispatchMessage(igAccountId, request, accessToken);
    }

    /**
     * Checks whether the target Instagram user follows the business/creator account
     * via the Instagram User Profile API ({@code /{version}/{igUserId}?fields=is_user_follow_business}).
     */
    public FollowerCheckStatus checkFollowerStatus(
            String targetIgUserId,
            String accessToken
    ) {
        if (!messagingEnabled) {
            throw new IllegalStateException("Instagram messaging is disabled");
        }
        validateInstagramId(targetIgUserId, "User ID");
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token is required");
        }

        try {
            ResponseEntity<FollowerProfileResponse> response = restClient.get()
                    .uri(builder -> builder
                            .path("/{version}/{userId}")
                            .queryParam("fields", "id,is_user_follow_business")
                            .build(apiVersion, targetIgUserId))
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(FollowerProfileResponse.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                return FollowerCheckStatus.UNKNOWN;
            }
            Boolean follows = response.getBody().isUserFollowBusiness();
            if (Boolean.TRUE.equals(follows)) {
                return FollowerCheckStatus.FOLLOWING;
            }
            if (Boolean.FALSE.equals(follows)) {
                return FollowerCheckStatus.NOT_FOLLOWING;
            }
            return FollowerCheckStatus.UNKNOWN;
        } catch (RestClientResponseException ex) {
            log.warn("Meta follower check returned HTTP {} for targetIgUserId={}",
                    ex.getStatusCode().value(), targetIgUserId);
            return FollowerCheckStatus.UNKNOWN;
        } catch (RestClientException ex) {
            log.warn("Meta follower check failed for targetIgUserId={}: {}",
                    targetIgUserId, ex.getMessage());
            return FollowerCheckStatus.UNKNOWN;
        }
    }

    private PrivateReplyResponse dispatchMessage(
            String igAccountId,
            PrivateReplyRequest request,
            String accessToken
    ) {
        if (!messagingEnabled) {
            throw new IllegalStateException("Instagram messaging is disabled");
        }

        validateInstagramId(igAccountId, "Instagram account ID");

        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token is required");
        }

        try {
            ResponseEntity<PrivateReplyResponse> response = restClient.post()
                    .uri("/{version}/{igAccountId}/messages", apiVersion, igAccountId)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toEntity(PrivateReplyResponse.class);

            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new IllegalStateException("META_DELIVERY_UNKNOWN");
            }

            PrivateReplyResponse body = response.getBody();
            if (body == null
                    || body.messageId() == null
                    || body.messageId().isBlank()
                    || body.recipientId() == null
                    || body.recipientId().isBlank()) {
                throw new IllegalStateException("META_INVALID_RESPONSE");
            }

            return body;
        } catch (RestClientResponseException exception) {
            int statusCode = exception.getStatusCode().value();
            throw new IllegalStateException("META_HTTP_" + statusCode);
        } catch (ResourceAccessException exception) {
            throw new IllegalStateException("META_DELIVERY_UNKNOWN");
        } catch (RestClientException exception) {
            throw new IllegalStateException("META_DELIVERY_UNKNOWN");
        }
    }

    /**
     * Posts a public reply under the triggering Instagram comment via {@code /{version}/{commentId}/replies}.
     */
    public String postPublicCommentReply(
            String commentId,
            String replyMessage,
            String accessToken
    ) {
        if (!messagingEnabled) {
            throw new IllegalStateException("Instagram messaging is disabled");
        }

        validateInstagramId(commentId, "Comment ID");

        if (replyMessage == null || replyMessage.isBlank()) {
            throw new IllegalArgumentException("Public reply message is required");
        }
        String normalizedMessage = replyMessage.strip();
        if (normalizedMessage.length() > 1000) {
            throw new IllegalArgumentException("Public reply message must not exceed 1000 characters");
        }
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token is required");
        }

        try {
            ResponseEntity<String> response = restClient.post()
                    .uri("/{version}/{commentId}/replies", apiVersion, commentId)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(Map.of("message", normalizedMessage))
                    .retrieve()
                    .toEntity(String.class);

            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new IllegalStateException("META_COMMENT_REPLY_FAILED");
            }
            return response.getBody();
        } catch (RestClientResponseException exception) {
            log.warn("Meta public comment reply rejected for commentId={} status={} body={}",
                    commentId, exception.getStatusCode().value(), exception.getResponseBodyAsString());
            throw new IllegalStateException("COMMENT_REPLY_HTTP_" + exception.getStatusCode().value());
        } catch (RestClientException exception) {
            throw new IllegalStateException("META_COMMENT_REPLY_FAILED");
        }
    }

    private void validateInstagramId(String value, String fieldName) {
        if (value == null || !value.matches("[0-9]{1,100}")) {
            throw new IllegalArgumentException(fieldName + " is invalid");
        }
    }

    record FollowerProfileResponse(
            String id,
            @JsonProperty("is_user_follow_business")
            Boolean isUserFollowBusiness
    ) {}
}
