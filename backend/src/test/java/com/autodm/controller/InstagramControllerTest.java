package com.autodm.controller;

import com.autodm.dto.ShortLivedTokenResponse;
import com.autodm.dto.LongLivedTokenResponse;
import com.autodm.dto.InstagramProfileResponse;

import com.autodm.service.InstagramAccountService;
import com.autodm.service.InstagramOAuthService;
import com.autodm.service.OAuthStateService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.HttpStatus;

import java.security.Principal;
import java.time.Instant;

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

        accountService = mock(InstagramAccountService.class);
        oauthService = mock(InstagramOAuthService.class);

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
                        "dummy-short-token",
                        "123456789"
                ));

        when(oauthService.exchangeForLongLivedToken(
                "dummy-short-token"))
                .thenReturn(new LongLivedTokenResponse(
                        "dummy-long-token",
                        "bearer",
                        5184000L
                ));

        when(oauthService.fetchProfile("dummy-long-token"))
                .thenReturn(new InstagramProfileResponse(
                        "123456789",
                        "test_instagram"
                ));

        var response = controller.callback(
                "dummy-code",
                state,
                null,
                principal,
                request
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());

        assertNotNull(response.getBody());

        assertEquals(true,
                response.getBody().get("connected"));

        assertEquals("test_instagram",
                response.getBody().get("username"));

        verify(accountService).saveAccount(
                eq("testuser@example.com"),
                eq("123456789"),
                eq("test_instagram"),
                eq("dummy-long-token"),
                any(Instant.class)
        );

        assertFalse(stateService.validateState(
                session,
                state,
                principal.getName()
        ));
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

        assertEquals(false,
                response.getBody().get("connected"));

        verifyNoInteractions(oauthService);
        verifyNoInteractions(accountService);
    }
}