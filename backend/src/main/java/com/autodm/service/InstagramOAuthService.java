package com.autodm.service;

import com.autodm.dto.InstagramAccountsResponse;
import com.autodm.dto.InstagramProfileResponse;
import com.autodm.dto.ShortLivedTokenResponse;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
public class InstagramOAuthService {

    private static final String AUTHORIZATION_URL =
            "https://www.facebook.com/dialog/oauth";
    private static final String SHORT_LIVED_TOKEN_URL =
            "https://graph.facebook.com/v25.0/oauth/access_token";
    private static final String INSTAGRAM_ACCOUNTS_URL =
            "https://graph.facebook.com/v25.0/me/assigned_instagram_accounts";
    private static final String GRAPH_BASE_URL =
            "https://graph.facebook.com/v25.0";

    private final String redirectUri;
    private final String metaAppId;
    private final String metaAppSecret;
    private final String metaLoginConfigId;
    private final RestClient restClient;

    @Autowired
    public InstagramOAuthService(
            @Value("${instagram.redirect-uri}") String redirectUri,
            @Value("${meta.app-id}") String metaAppId,
            @Value("${meta.app-secret}") String metaAppSecret,
            @Value("${meta.login-config-id}") String metaLoginConfigId
    ) {
        this(redirectUri, metaAppId, metaAppSecret, metaLoginConfigId, createRestClient());
    }

    InstagramOAuthService(
            String redirectUri,
            String metaAppId,
            String metaAppSecret,
            String metaLoginConfigId,
            RestClient restClient
    ) {
        this.redirectUri = redirectUri == null ? "" : redirectUri;
        this.metaAppId = metaAppId == null ? "" : metaAppId;
        this.metaAppSecret = metaAppSecret == null ? "" : metaAppSecret;
        this.metaLoginConfigId = metaLoginConfigId == null ? "" : metaLoginConfigId;
        this.restClient = restClient;
    }

    private static RestClient createRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    public String buildAuthorizationUrl(String state) {
        if (metaAppId.isBlank() || metaLoginConfigId.isBlank() || redirectUri.isBlank()) {
            throw new IllegalStateException("Meta Unified Login credentials not configured");
        }
        if (state == null || state.isBlank()) {
            throw new IllegalArgumentException("OAuth state is required");
        }

        return UriComponentsBuilder
                .fromUriString(AUTHORIZATION_URL)
                .queryParam("client_id", metaAppId)
                .queryParam("config_id", metaLoginConfigId)
                .queryParam("display", "popup")
                .queryParam("override_default_response_type", true)
                .queryParam("redirect_uri", "{redirectUri}")
                .queryParam("response_type", "code")
                .queryParam("state", "{state}")
                .queryParam("prompt", "login")
                .encode()
                .buildAndExpand(redirectUri, state)
                .toUriString();
    }

    public ShortLivedTokenResponse exchangeCodeForToken(String code) {
        if (metaAppId.isBlank() || metaAppSecret.isBlank() || redirectUri.isBlank()) {
            throw new IllegalStateException("Meta OAuth credentials not configured");
        }
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Authorization code is required");
        }

        ShortLivedTokenResponse response = restClient.get()
                .uri(SHORT_LIVED_TOKEN_URL
                                + "?client_id={appId}"
                                + "&client_secret={secret}"
                                + "&redirect_uri={redirectUri}"
                                + "&code={code}",
                        metaAppId,
                        metaAppSecret,
                        redirectUri,
                        code)
                .retrieve()
                .body(ShortLivedTokenResponse.class);

        if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
            throw new IllegalStateException("Meta token exchange failed");
        }

        return response;
    }

    public ShortLivedTokenResponse refreshLongLivedToken(String currentAccessToken) {
        if (metaAppId.isBlank() || metaAppSecret.isBlank()) {
            throw new IllegalStateException("Meta OAuth credentials not configured");
        }
        if (currentAccessToken == null || currentAccessToken.isBlank()) {
            throw new IllegalArgumentException("Access token is required for refresh");
        }

        ShortLivedTokenResponse response = restClient.get()
                .uri(SHORT_LIVED_TOKEN_URL
                                + "?grant_type=fb_exchange_token"
                                + "&client_id={appId}"
                                + "&client_secret={secret}"
                                + "&fb_exchange_token={token}",
                        metaAppId,
                        metaAppSecret,
                        currentAccessToken)
                .retrieve()
                .body(ShortLivedTokenResponse.class);

        if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
            throw new IllegalStateException("Meta token refresh failed");
        }

        return response;
    }

    public Optional<String> fetchMetaUserId(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return Optional.empty();
        }
        try {
            MetaMeResponse response = restClient.get()
                    .uri(GRAPH_BASE_URL + "/me?fields=id")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(MetaMeResponse.class);

            if (response != null && response.id() != null && !response.id().isBlank()) {
                return Optional.of(response.id().strip());
            }
            return Optional.empty();
        } catch (RestClientException ex) {
            log.debug("Unable to fetch Meta app-scoped user id: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record MetaMeResponse(String id) {
    }

    public List<InstagramProfileResponse> fetchInstagramAccounts(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token is required");
        }

        InstagramAccountsResponse response = restClient.get()
                .uri(INSTAGRAM_ACCOUNTS_URL + "?fields=id,username")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(InstagramAccountsResponse.class);

        if (response == null || response.data() == null || response.data().isEmpty()) {
            throw new IllegalStateException("No assigned Instagram accounts found");
        }

        return response.data();
    }

    public boolean subscribeToCommentWebhooks(String igUserId, String accessToken) {
        return subscribeToCommentWebhooksDetailed(igUserId, accessToken).subscribed();
    }

    public WebhookSubscriptionResult subscribeToCommentWebhooksDetailed(String igUserId, String accessToken) {
        if (igUserId == null || igUserId.isBlank() || accessToken == null || accessToken.isBlank()) {
            return new WebhookSubscriptionResult(false, "Missing Instagram user ID or access token");
        }

        WebhookSubscriptionResult fullResult = subscribeFields(igUserId, accessToken, "comments,messages,messaging_postbacks");
        if (fullResult.subscribed()) {
            return fullResult;
        }
        WebhookSubscriptionResult commentMessageResult = subscribeFields(igUserId, accessToken, "comments,messages");
        if (commentMessageResult.subscribed()) {
            return commentMessageResult;
        }
        return subscribeFields(igUserId, accessToken, "comments");
    }

    private WebhookSubscriptionResult subscribeFields(String igUserId, String accessToken, String fields) {
        try {
            String body = restClient.post()
                    .uri(GRAPH_BASE_URL + "/{igUserId}/subscribed_apps?subscribed_fields={fields}", igUserId, fields)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(String.class);

            log.info("Meta subscribed_apps response for igUserId={} fields={}", igUserId, fields);
            boolean ok = body != null && body.contains("true");
            return ok
                    ? new WebhookSubscriptionResult(true, null)
                    : new WebhookSubscriptionResult(false, "Meta subscribed_apps returned unexpected response");
        } catch (RestClientResponseException ex) {
            log.warn("Meta subscribed_apps failed for igUserId={} fields={} status={}",
                    igUserId, fields, ex.getStatusCode());
            String reason = "Meta HTTP " + ex.getStatusCode().value();
            return new WebhookSubscriptionResult(false, reason);
        } catch (RestClientException ex) {
            log.warn("Meta subscribed_apps error for igUserId={} fields={}: {}", igUserId, fields, ex.getClass().getSimpleName());
            return new WebhookSubscriptionResult(false, "Network error while subscribing webhooks");
        }
    }

    public void unsubscribeWebhooks(String igUserId, String accessToken) {
        if (accessToken == null || accessToken.isBlank() || igUserId == null || igUserId.isBlank()) {
            return;
        }
        try {
            restClient.delete()
                    .uri(GRAPH_BASE_URL + "/{igUserId}/subscribed_apps", igUserId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            log.debug("Best-effort webhook unsubscribe failed for igUserId={}: {}", igUserId, ex.getMessage());
        }
    }

    public void revokePermissions(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return;
        }
        try {
            restClient.delete()
                    .uri(GRAPH_BASE_URL + "/me/permissions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            log.debug("Best-effort permission revocation failed: {}", ex.getMessage());
        }
    }

    public void revokeAccess(String igUserId, String accessToken) {
        unsubscribeWebhooks(igUserId, accessToken);
        revokePermissions(accessToken);
    }

    public record WebhookSubscriptionResult(boolean subscribed, String errorMessage) {
    }
}
