package com.autodm.service;

import com.autodm.dto.ShortLivedTokenResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.GET;

class InstagramOAuthServiceTest {

    @Test
    void shouldExchangeShortLivedTokenForLongLivedToken() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        InstagramOAuthService service = new InstagramOAuthService(
                builder.build(),
                "https://example.com/api/instagram/oauth/callback",
                "app-123",
                "secret-456",
                "config-789"
        );

        server.expect(requestTo("https://graph.facebook.com/v25.0/oauth/access_token"
                        + "?grant_type=fb_exchange_token"
                        + "&client_id=app-123"
                        + "&client_secret=secret-456"
                        + "&fb_exchange_token=short-token-xyz"))
                .andExpect(method(GET))
                .andRespond(withSuccess("""
                        {"access_token":"long-token-abc","token_type":"bearer","expires_in":5183944}
                        """, MediaType.APPLICATION_JSON));

        ShortLivedTokenResponse result = service.exchangeForLongLivedToken("short-token-xyz");

        assertEquals("long-token-abc", result.accessToken());
        assertEquals("bearer", result.tokenType());
        assertEquals(5183944L, result.expiresIn());
        server.verify();
    }
}
