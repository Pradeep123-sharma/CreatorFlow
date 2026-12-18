package com.autodm.config;

import com.autodm.controller.InstagramController;
import com.autodm.dto.InstagramProfileResponse;
import com.autodm.dto.ShortLivedTokenResponse;
import com.autodm.service.InstagramAccountService;
import com.autodm.service.InstagramOAuthService;
import com.autodm.service.MonthlyDmUsageService;
import com.autodm.service.OAuthStateService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InstagramController.class)
@Import({SecurityConfig.class, OAuthStateService.class})
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.encryption.key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class SecurityConfigOAuthTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OAuthStateService stateService;

    @MockitoBean
    private InstagramAccountService accountService;

    @MockitoBean
    private InstagramOAuthService oauthService;

    @MockitoBean
    private MonthlyDmUsageService monthlyDmUsageService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRequireAuthenticationForInstagramConnect() throws Exception {
        mockMvc.perform(get("/api/instagram/connect")
                        .accept(MediaType.TEXT_HTML))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/login"));
    }

    @Test
    void shouldAllowOAuthCallbackWithoutSessionCookieAndRedirectBackToOriginatingFrontend() throws Exception {
        MockHttpSession connectSession = new MockHttpSession();
        String state = stateService.generateState(
                connectSession,
                "creator@example.com",
                "http://localhost:5173"
        );

        when(oauthService.exchangeCodeForToken("auth-code"))
                .thenReturn(new ShortLivedTokenResponse("ig-access-token", "bearer", null));
        when(oauthService.fetchInstagramAccounts("ig-access-token"))
                .thenReturn(List.of(new InstagramProfileResponse("178414000001", "creator_demo")));

        mockMvc.perform(get("/api/instagram/oauth/callback")
                        .param("code", "auth-code")
                        .param("state", state)
                        .accept(MediaType.TEXT_HTML))
                .andExpect(status().isFound())
                .andExpect(header().string(
                        "Location",
                        "http://localhost:5173/instagram?oauth=success&username=creator_demo"
                ));

        verify(accountService).saveAccount(
                "creator@example.com",
                "178414000001",
                "creator_demo",
                "ig-access-token",
                null
        );
    }

    @Test
    void shouldAllowAuthenticatedConnectAndPreserveRefererFrontendOrigin() throws Exception {
        when(oauthService.buildAuthorizationUrl(anyString()))
                .thenAnswer(inv -> "https://www.facebook.com/dialog/oauth?state=" + inv.getArgument(0));

        mockMvc.perform(get("/api/instagram/connect")
                        .with(user("creator@example.com").roles("USER"))
                        .header("Referer", "http://localhost:5173/instagram"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("https://www.facebook.com/dialog/oauth?state=")));
    }
}
