
package com.autodm.controller;

import com.autodm.dto.ShortLivedTokenResponse;
import com.autodm.dto.InstagramProfileResponse;

import com.autodm.service.InstagramAccountService;
import com.autodm.service.InstagramOAuthService;
import com.autodm.service.OAuthStateService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;

import java.security.Principal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class InstagramControllerTest {

    private InstagramAccountService accountService;
    private InstagramOAuthService oauthService;
    private OAuthStateService stateService;

    private InstagramController controller;

    private MockHttpSession session;
    private MockHttpServletRequest request;

    private Principal principal;

    @BeforeEach
    void setUp() {

        accountService =
                mock(InstagramAccountService.class);

        oauthService =
                mock(InstagramOAuthService.class);

        stateService = new OAuthStateService();

        controller = new InstagramController(
                accountService,
                oauthService,
                stateService
        );

        session = new MockHttpSession();

        request = new MockHttpServletRequest();
        request.setSession(session);

        principal = () -> "testuser@example.com";
    }

    @Test
    void shouldConnectInstagramSuccessfully() {

        String state = stateService.generateState(
                session,
                principal.getName()
        );

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse(
                        "dummy-access-token",
                        "bearer",
                        null
                ));

        when(oauthService.fetchInstagramAccounts(
                "dummy-access-token"))
                .thenReturn(List.of(
                        new InstagramProfileResponse(
                                "123456789",
                                "test_instagram"
                        )
                ));

        var response = controller.callback(
                "dummy-code",
                state,
                null,
                principal,
                request
        );

        assertEquals(
                HttpStatus.OK,
                response.getStatusCode()
        );

        assertNotNull(response.getBody());

        assertEquals(
                true,
                response.getBody().get("connected")
        );

        assertEquals(
                "123456789",
                response.getBody().get("igUserId")
        );

        assertEquals(
                "test_instagram",
                response.getBody().get("username")
        );

        assertNull(
                response.getBody().get("tokenExpiresAt")
        );

        verify(accountService).saveAccount(
                eq("testuser@example.com"),
                eq("123456789"),
                eq("test_instagram"),
                eq("dummy-access-token"),
                isNull()
        );

        assertFalse(stateService.validateState(
                session,
                state,
                principal.getName()
        ));
    }

    @Test
    void shouldConnectInstagramWithExpiringToken() {

        String state = stateService.generateState(
                session,
                principal.getName()
        );

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse(
                        "dummy-access-token",
                        "bearer",
                        3600L
                ));

        when(oauthService.fetchInstagramAccounts(
                "dummy-access-token"))
                .thenReturn(List.of(
                        new InstagramProfileResponse(
                                "123456789",
                                "test_instagram"
                        )
                ));

        Instant before = Instant.now();

        var response = controller.callback(
                "dummy-code",
                state,
                null,
                principal,
                request
        );

        Instant after = Instant.now();

        assertEquals(
                HttpStatus.OK,
                response.getStatusCode()
        );

        assertNotNull(response.getBody());

        assertEquals(
                true,
                response.getBody().get("connected")
        );

        verify(accountService).saveAccount(
                eq("testuser@example.com"),
                eq("123456789"),
                eq("test_instagram"),
                eq("dummy-access-token"),
                argThat(expiry ->
                        expiry != null
                                && !expiry.isBefore(
                                before.plusSeconds(3600))
                                && !expiry.isAfter(
                                after.plusSeconds(3600))
                )
        );
    }

    @Test
    void shouldRejectInvalidOAuthState() {

        stateService.generateState(
                session,
                principal.getName()
        );

        var response = controller.callback(
                "dummy-code",
                "invalid-state",
                null,
                principal,
                request
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                response.getStatusCode()
        );

        assertNotNull(response.getBody());

        assertEquals(
                false,
                response.getBody().get("connected")
        );

        verifyNoInteractions(oauthService);
        verifyNoInteractions(accountService);
    }

    @Test
    void shouldRejectReusedOAuthState() {

        String state = stateService.generateState(
                session,
                principal.getName()
        );

        assertTrue(stateService.validateState(
                session,
                state,
                principal.getName()
        ));

        var response = controller.callback(
                "dummy-code",
                state,
                null,
                principal,
                request
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                response.getStatusCode()
        );

        verifyNoInteractions(oauthService);
        verifyNoInteractions(accountService);
    }

    @Test
    void shouldRedirectBrowserToFrontendOnOAuthCallbackSuccess() {
        String state = stateService.generateState(session, principal.getName());
        request.addHeader("Accept", "text/html,application/xhtml+xml");

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse("dummy-access-token", "bearer", null));
        when(oauthService.fetchInstagramAccounts("dummy-access-token"))
                .thenReturn(List.of(new InstagramProfileResponse("123456789", "test_instagram")));

        var response = controller.callback("dummy-code", state, null, principal, request);

        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        assertNotNull(response.getHeaders().getLocation());
        assertEquals("/dashboard?oauth=success&username=test_instagram",
                response.getHeaders().getLocation().toString());
    }

    @Test
    void shouldRedirectBrowserToFrontendOnOAuthCancellation() {
        String state = stateService.generateState(session, principal.getName());
        request.addHeader("Accept", "text/html");

        var response = controller.callback(null, state, "access_denied", principal, request);

        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        assertNotNull(response.getHeaders().getLocation());
        assertEquals("/dashboard?oauth=error&reason=cancelled",
                response.getHeaders().getLocation().toString());
        verifyNoInteractions(oauthService);
    }

    @Test
    void shouldReturnConflictWhenAccountConnectedToAnotherUser() {
        String state = stateService.generateState(session, principal.getName());

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse("dummy-access-token", "bearer", null));
        when(oauthService.fetchInstagramAccounts("dummy-access-token"))
                .thenReturn(List.of(new InstagramProfileResponse("123456789", "test_instagram")));
        doThrow(new IllegalStateException("Instagram account already connected to another user"))
                .when(accountService).saveAccount(anyString(), anyString(), anyString(), anyString(), any());

        var response = controller.callback("dummy-code", state, null, principal, request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(false, response.getBody().get("connected"));
    }

    @Test
    void shouldConnectMultipleInstagramAccountsInSingleCallback() {
        String state = stateService.generateState(session, principal.getName());
        request.addHeader("Accept", "text/html");

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse("dummy-access-token", "bearer", null));
        when(oauthService.fetchInstagramAccounts("dummy-access-token"))
                .thenReturn(List.of(
                        new InstagramProfileResponse("111", "creator_one"),
                        new InstagramProfileResponse("222", "creator_two")
                ));

        var response = controller.callback("dummy-code", state, null, principal, request);

        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        assertNotNull(response.getHeaders().getLocation());
        assertEquals("/dashboard?oauth=success&username=creator_one,creator_two&count=2",
                response.getHeaders().getLocation().toString());
        verify(accountService).saveAccount("testuser@example.com", "111", "creator_one", "dummy-access-token", null);
        verify(accountService).saveAccount("testuser@example.com", "222", "creator_two", "dummy-access-token", null);
    }

    @Test
    void shouldDisconnectSingleAccountWhenAccountIdProvided() {
        var response = controller.disconnect(42L, principal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(accountService).disconnect("testuser@example.com", 42L);
    }

    @Test
    void shouldRedirectWithNoAccountsFoundReasonWhenMetaReturnsNoAssignedAccounts() {
        String state = stateService.generateState(session, principal.getName());
        request.addHeader("Accept", "text/html");

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse("dummy-access-token", "bearer", null));
        when(oauthService.fetchInstagramAccounts("dummy-access-token"))
                .thenThrow(new IllegalStateException("No assigned Instagram accounts found"));

        var response = controller.callback("dummy-code", state, null, principal, request);

        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        assertNotNull(response.getHeaders().getLocation());
        assertEquals("/dashboard?oauth=error&reason=no_accounts_found",
                response.getHeaders().getLocation().toString());
    }

    @Test
    void shouldCompleteCrossOriginCallbackWithoutSessionAndRedirectBackToOriginatingFrontend() {
        MockHttpServletRequest connectRequest = new MockHttpServletRequest();
        connectRequest.setSession(session);
        connectRequest.addHeader("Referer", "http://localhost:5173/dashboard");

        when(oauthService.buildAuthorizationUrl(anyString())).thenAnswer(inv -> {
            String generatedState = inv.getArgument(0, String.class);
            return "https://www.facebook.com/dialog/oauth?state=" + generatedState;
        });

        var connectResponse = controller.connect(null, principal, session, connectRequest);
        assertEquals(HttpStatus.FOUND, connectResponse.getStatusCode());
        String location = connectResponse.getHeaders().getLocation().toString();
        String generatedState = location.substring(location.indexOf("state=") + "state=".length());

        MockHttpServletRequest callbackRequest = new MockHttpServletRequest();
        callbackRequest.addHeader("Accept", "text/html");

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse("dummy-access-token", "bearer", null));
        when(oauthService.fetchInstagramAccounts("dummy-access-token"))
                .thenReturn(List.of(new InstagramProfileResponse("123456789", "test_instagram")));

        var callbackResponse = controller.callback("dummy-code", generatedState, null, null, callbackRequest);

        assertEquals(HttpStatus.FOUND, callbackResponse.getStatusCode());
        assertNotNull(callbackResponse.getHeaders().getLocation());
        assertEquals("http://localhost:5173/dashboard?oauth=success&username=test_instagram",
                callbackResponse.getHeaders().getLocation().toString());
        verify(accountService).saveAccount(
                "testuser@example.com",
                "123456789",
                "test_instagram",
                "dummy-access-token",
                null
        );
    }

    @Test
    void shouldIgnoreUntrustedRefererAndFrontendOriginOnConnect() {
        MockHttpServletRequest connectRequest = new MockHttpServletRequest();
        connectRequest.setSession(session);
        connectRequest.setScheme("https");
        connectRequest.setServerName("app.example.com");
        connectRequest.setServerPort(443);
        connectRequest.addHeader("Referer", "https://evil.com/phish");

        when(oauthService.buildAuthorizationUrl(anyString())).thenAnswer(inv -> {
            String generatedState = inv.getArgument(0, String.class);
            return "https://www.facebook.com/dialog/oauth?state=" + generatedState;
        });

        var connectResponse = controller.connect(
                "https://attacker.ngrok-free.dev",
                principal,
                session,
                connectRequest
        );
        String location = connectResponse.getHeaders().getLocation().toString();
        String generatedState = location.substring(location.indexOf("state=") + "state=".length());

        MockHttpServletRequest callbackRequest = new MockHttpServletRequest();
        callbackRequest.addHeader("Accept", "text/html");

        var callbackResponse = controller.callback(null, generatedState, "access_denied", null, callbackRequest);

        assertEquals(HttpStatus.FOUND, callbackResponse.getStatusCode());
        assertEquals("https://app.example.com/dashboard?oauth=error&reason=cancelled",
                callbackResponse.getHeaders().getLocation().toString());
    }

    @Test
    void shouldUpgradeShortLivedTokenToLongLivedTokenDuringCallback() {
        String state = stateService.generateState(session, principal.getName());

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse("short-token", "bearer", 3600L));
        when(oauthService.exchangeForLongLivedToken("short-token"))
                .thenReturn(new ShortLivedTokenResponse("long-lived-token", "bearer", 5183944L));
        when(oauthService.fetchInstagramAccounts("long-lived-token"))
                .thenReturn(List.of(new InstagramProfileResponse("123456789", "test_instagram")));

        Instant before = Instant.now();
        var response = controller.callback("dummy-code", state, null, principal, request);
        Instant after = Instant.now();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(accountService).saveAccount(
                eq("testuser@example.com"),
                eq("123456789"),
                eq("test_instagram"),
                eq("long-lived-token"),
                argThat(expiry -> expiry != null
                        && !expiry.isBefore(before.plusSeconds(5183944L))
                        && !expiry.isAfter(after.plusSeconds(5183944L)))
        );
    }

    @Test
    void shouldFallbackToInitialTokenWhenLongLivedExchangeFails() {
        String state = stateService.generateState(session, principal.getName());

        when(oauthService.exchangeCodeForToken("dummy-code"))
                .thenReturn(new ShortLivedTokenResponse("short-token", "bearer", 3600L));
        when(oauthService.exchangeForLongLivedToken("short-token"))
                .thenThrow(new RestClientException("exchange unsupported"));
        when(oauthService.fetchInstagramAccounts("short-token"))
                .thenReturn(List.of(new InstagramProfileResponse("123456789", "test_instagram")));

        var response = controller.callback("dummy-code", state, null, principal, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(accountService).saveAccount(
                eq("testuser@example.com"),
                eq("123456789"),
                eq("test_instagram"),
                eq("short-token"),
                any()
        );
    }
}
