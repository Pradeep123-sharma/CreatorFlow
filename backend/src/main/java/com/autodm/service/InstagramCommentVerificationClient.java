package com.autodm.service;

import com.autodm.dto.InstagramCommentResponse;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;

import org.springframework.http.MediaType;

import org.springframework.stereotype.Service;

import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.time.format.DateTimeParseException;

@Service
public class InstagramCommentVerificationClient {

    private final RestClient restClient;

    private final String apiVersion;

    public InstagramCommentVerificationClient(
            @Qualifier("instagramMessagingRestClient")
            RestClient restClient,

            @Value("${meta.messaging.api-version}")
            String apiVersion
    ) {

        if (apiVersion == null ||
                !apiVersion.matches("v[0-9]+\\.[0-9]+")) {

            throw new IllegalArgumentException(
                    "INVALID_META_API_VERSION"
            );
        }

        this.restClient = restClient;
        this.apiVersion = apiVersion;
    }

    public InstagramCommentResponse fetchComment(
            String commentId,
            String accessToken
    ) {

        validateInstagramId(
                commentId,
                "INVALID_COMMENT_ID"
        );

        if (accessToken == null ||
                accessToken.isBlank()) {

            throw new IllegalArgumentException(
                    "ACCESS_TOKEN_REQUIRED"
            );
        }

        try {

            var response = restClient.get()
                    .uri(builder -> builder
                            .path("/{version}/{commentId}")
                            .queryParam(
                                    "fields",
                                    "id,timestamp,media,from"
                            )
                            .build(apiVersion, commentId)
                    )
                    .headers(headers ->
                            headers.setBearerAuth(accessToken)
                    )
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toEntity(
                            InstagramCommentResponse.class
                    );

            if (!response.getStatusCode()
                    .is2xxSuccessful()) {

                throw new IllegalStateException(
                        "COMMENT_VERIFICATION_FAILED"
                );
            }

            var comment = response.getBody();

            validateResponse(comment, commentId);

            return comment;

        } catch (RestClientResponseException exception) {

            throw new IllegalStateException(
                    "COMMENT_HTTP_" +
                            exception.getStatusCode().value()
            );

        } catch (RestClientException exception) {

            throw new IllegalStateException(
                    "COMMENT_VERIFICATION_FAILED"
            );
        }
    }

    public Instant extractCreationTime(
            InstagramCommentResponse comment
    ) {

        if (comment == null ||
                comment.timestamp() == null ||
                comment.timestamp().isBlank()) {

            throw new IllegalStateException(
                    "COMMENT_TIMESTAMP_REQUIRED"
            );
        }

        try {

            String timestamp = comment.timestamp();


            timestamp = timestamp.replaceFirst(
                    "([+-][0-9]{2})([0-9]{2})$",
                    "$1:$2"
            );

            return Instant.parse(timestamp);

        } catch (DateTimeParseException exception) {

            throw new IllegalStateException(
                    "INVALID_COMMENT_TIMESTAMP"
            );
        }
    }

    private void validateResponse(
            InstagramCommentResponse comment,
            String requestedCommentId
    ) {

        if (comment == null) {

            throw new IllegalStateException(
                    "COMMENT_RESPONSE_REQUIRED"
            );
        }

        if (!requestedCommentId.equals(comment.id())) {

            throw new IllegalStateException(
                    "COMMENT_ID_MISMATCH"
            );
        }

        if (comment.media() == null ||
                comment.media().id() == null ||
                comment.media().id().isBlank()) {

            throw new IllegalStateException(
                    "COMMENT_MEDIA_REQUIRED"
            );
        }

        if (comment.from() == null ||
                comment.from().id() == null ||
                comment.from().id().isBlank()) {

            throw new IllegalStateException(
                    "COMMENT_AUTHOR_REQUIRED"
            );
        }

        extractCreationTime(comment);
    }

    private void validateInstagramId(
            String id,
            String errorCode
    ) {

        if (id == null ||
                !id.matches("[0-9]{1,100}")) {

            throw new IllegalArgumentException(
                    errorCode
            );
        }
    }
}
