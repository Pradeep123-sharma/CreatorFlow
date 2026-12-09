
package com.autodm.service;

import com.autodm.dto.PrivateReplyRequest;
import com.autodm.dto.PrivateReplyResponse;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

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

        validateInstagramId(commentId, "Comment ID");

        return PrivateReplyRequest.of(
                commentId,
                replyMessage
        );
    }

    public PrivateReplyResponse sendPrivateReply(
            String igAccountId,
            String commentId,
            String replyMessage,
            String accessToken
    ) {

        if (!messagingEnabled) {

            throw new IllegalStateException(
                    "Instagram messaging is disabled"
            );
        }

        validateInstagramId(
                igAccountId,
                "Instagram account ID"
        );

        if (accessToken == null || accessToken.isBlank()) {

            throw new IllegalArgumentException(
                    "Access token is required"
            );
        }

        PrivateReplyRequest request =
                preparePrivateReply(
                        commentId,
                        replyMessage
                );

        try {

            ResponseEntity<PrivateReplyResponse> response =
                    restClient.post()

                            .uri(
                                    "/{version}/{igAccountId}/messages",
                                    apiVersion,
                                    igAccountId
                            )

                            .headers(headers ->
                                    headers.setBearerAuth(accessToken)
                            )

                            .contentType(MediaType.APPLICATION_JSON)

                            .accept(MediaType.APPLICATION_JSON)

                            .body(request)

                            .retrieve()

                            .toEntity(PrivateReplyResponse.class);

            if (!response.getStatusCode().is2xxSuccessful()) {

                throw new IllegalStateException(
                        "META_DELIVERY_UNKNOWN"
                );
            }

            PrivateReplyResponse body = response.getBody();

            if (body == null ||
                    body.messageId() == null ||
                    body.messageId().isBlank() ||
                    body.recipientId() == null ||
                    body.recipientId().isBlank()) {

                throw new IllegalStateException(
                        "META_INVALID_RESPONSE"
                );
            }

            return body;

        } catch (RestClientResponseException exception) {

            int statusCode =
                    exception.getStatusCode().value();

            throw new IllegalStateException(
                    "META_HTTP_" + statusCode
            );

        } catch (ResourceAccessException exception) {

            throw new IllegalStateException(
                    "META_DELIVERY_UNKNOWN"
            );

        } catch (RestClientException exception) {

            throw new IllegalStateException(
                    "META_DELIVERY_UNKNOWN"
            );
        }
    }

    private void validateInstagramId(
            String value,
            String fieldName
    ) {

        if (value == null ||
                !value.matches("[0-9]{1,100}")) {

            throw new IllegalArgumentException(
                    fieldName + " is invalid"
            );
        }
    }
}
