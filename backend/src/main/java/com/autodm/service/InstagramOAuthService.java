package com.autodm.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import com.autodm.dto.ShortLivedTokenResponse;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import com.autodm.dto.LongLivedTokenResponse;
import com.autodm.dto.InstagramProfileResponse;
import org.springframework.http.HttpHeaders;


@Service
public class InstagramOAuthService {

    @Value("${instagram.app-id}")
    private String appId;

    @Value("${instagram.app-secret}")
    private String appSecret;

    @Value("${instagram.redirect-uri}")
    private String redirectUri;

    private static final String AUTHORIZATION_URL =
            "https://www.instagram.com/oauth/authorize";

    private static final String SCOPES =
            "instagram_business_basic,"
                    + "instagram_business_manage_messages,"
                    + "instagram_business_manage_comments";

    public String buildAuthorizationUrl(String state) {

        if (appId.isBlank() || redirectUri.isBlank()) {
            throw new IllegalStateException(
                    "Instagram OAuth credentials not configured"
            );
        }

        return UriComponentsBuilder
                .fromUriString(AUTHORIZATION_URL)
                .queryParam("client_id", appId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", SCOPES)
                .queryParam("state", state)
                .build()
                .encode()
                .toUriString();
    }


    private final RestClient restClient = RestClient.create();

    private static final String SHORT_LIVED_TOKEN_URL =
            "https://api.instagram.com/oauth/access_token";

    public ShortLivedTokenResponse exchangeCodeForToken(
            String code) {

        if (appId.isBlank() || appSecret.isBlank()
                || redirectUri.isBlank()) {

            throw new IllegalStateException(
                    "Instagram OAuth credentials not configured"
            );
        }

        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException(
                    "Authorization code is required"
            );
        }

        MultiValueMap<String, String> formData =
                new LinkedMultiValueMap<>();

        formData.add("client_id", appId);
        formData.add("client_secret", appSecret);
        formData.add("grant_type", "authorization_code");
        formData.add("redirect_uri", redirectUri);
        formData.add("code", code);

        ShortLivedTokenResponse response = restClient.post()
                .uri(SHORT_LIVED_TOKEN_URL)
                .contentType(
                        MediaType.APPLICATION_FORM_URLENCODED
                )
                .body(formData)
                .retrieve()
                .body(ShortLivedTokenResponse.class);

        if (response == null
                || response.accessToken() == null
                || response.accessToken().isBlank()) {

            throw new IllegalStateException(
                    "Instagram token exchange failed"
            );
        }

        return response;
    }

    private static final String LONG_LIVED_TOKEN_URL =
            "https://graph.instagram.com/access_token";

    public LongLivedTokenResponse exchangeForLongLivedToken(
            String shortLivedToken) {

        if (appSecret.isBlank()) {
            throw new IllegalStateException(
                    "Instagram App Secret not configured"
            );
        }

        if (shortLivedToken == null
                || shortLivedToken.isBlank()) {

            throw new IllegalArgumentException(
                    "Short-lived access token is required"
            );
        }

        LongLivedTokenResponse response = restClient.get()
                .uri(LONG_LIVED_TOKEN_URL
                                + "?grant_type=ig_exchange_token"
                                + "&client_secret={secret}"
                                + "&access_token={token}",
                        appSecret,
                        shortLivedToken)
                .retrieve()
                .body(LongLivedTokenResponse.class);

        if (response == null
                || response.accessToken() == null
                || response.accessToken().isBlank()
                || response.expiresIn() == null
                || response.expiresIn() <= 0) {

            throw new IllegalStateException(
                    "Long-lived token exchange failed"
            );
        }

        return response;
    }

    private static final String PROFILE_URL =
            "https://graph.instagram.com/me";

    public InstagramProfileResponse fetchProfile(
            String accessToken) {

        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException(
                    "Access token is required"
            );
        }

        InstagramProfileResponse response = restClient.get()
                .uri(PROFILE_URL + "?fields=user_id,username")
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + accessToken
                )
                .retrieve()
                .body(InstagramProfileResponse.class);

        if (response == null
                || response.userId() == null
                || response.userId().isBlank()
                || response.username() == null
                || response.username().isBlank()) {

            throw new IllegalStateException(
                    "Instagram profile fetch failed"
            );
        }

        return response;
    }
}