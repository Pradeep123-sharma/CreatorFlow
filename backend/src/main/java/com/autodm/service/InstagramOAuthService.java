package com.autodm.service;

import com.autodm.dto.InstagramAccountsResponse;
import com.autodm.dto.InstagramProfileResponse;
import com.autodm.dto.ShortLivedTokenResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

@Slf4j
@Service
public class InstagramOAuthService {

    private static final String AUTHORIZATION_URL =
            "https://www.facebook.com/dialog/oauth";
    private static final String SHORT_LIVED_TOKEN_URL =
            "https://graph.facebook.com/v25.0/oauth/access_token";
    private static final String INSTAGRAM_ACCOUNTS_URL =
            "https://graph.facebook.com/v25.0/me/assigned_instagram_accounts";
    public static final long SHORT_LIVED_THRESHOLD_SECONDS = 7L * 24 * 3600;

    @Value("${instagram.redirect-uri}")
    private String redirectUri;

    @Value("${meta.app-id}")
    private String metaAppId;

    @Value("${meta.app-secret}")
    private String metaAppSecret;

    @Value("${meta.login-config-id}")
    private String metaLoginConfigId;

    private final RestClient restClient;

    @Autowired
    public InstagramOAuthService() {
        this.restClient = createRestClient();
    }

    InstagramOAuthService(
            RestClient restClient,
            String redirectUri,
            String metaAppId,
            String metaAppSecret,
            String metaLoginConfigId
    ) {
        this.restClient = restClient;
        this.redirectUri = redirectUri;
        this.metaAppId = metaAppId;
        this.metaAppSecret = metaAppSecret;
        this.metaLoginConfigId = metaLoginConfigId;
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

    public ShortLivedTokenResponse exchangeForLongLivedToken(String shortLivedToken) {
        if (metaAppId.isBlank() || metaAppSecret.isBlank()) {
            throw new IllegalStateException("Meta OAuth credentials not configured");
        }
        if (shortLivedToken == null || shortLivedToken.isBlank()) {
            throw new IllegalArgumentException("Short-lived access token is required");
        }

        ShortLivedTokenResponse response = restClient.get()
                .uri(SHORT_LIVED_TOKEN_URL
                                + "?grant_type=fb_exchange_token"
                                + "&client_id={appId}"
                                + "&client_secret={secret}"
                                + "&fb_exchange_token={token}",
                        metaAppId,
                        metaAppSecret,
                        shortLivedToken)
                .retrieve()
                .body(ShortLivedTokenResponse.class);

        if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
            throw new IllegalStateException("Meta long-lived token exchange failed");
        }

        return response;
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
}
