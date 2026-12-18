package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import com.autodm.dto.CurrentSubscriptionResponse;
import com.autodm.dto.SubscriptionUsageResponse;
import com.autodm.service.SubscriptionReadService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CurrentSubscriptionController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100"
})
class CurrentSubscriptionControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SubscriptionReadService subscriptionReadService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRequireAuthenticationForCurrentSubscriptionAndUsage() throws Exception {
        mockMvc.perform(get("/api/subscriptions/me").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/subscriptions/me/usage").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldResolveSubscriptionAndUsageFromThePrincipalOnly() throws Exception {
        when(subscriptionReadService.getCurrentSubscription("creator@example.com"))
                .thenReturn(new CurrentSubscriptionResponse("NO_ACTIVE_SUBSCRIPTION", null, List.of()));
        when(subscriptionReadService.getCurrentUsage("creator@example.com"))
                .thenReturn(new SubscriptionUsageResponse("NO_ACTIVE_SUBSCRIPTION", null, null, null, null, null));

        mockMvc.perform(get("/api/subscriptions/me")
                        .param("userId", "999")
                        .with(user("creator@example.com").roles("USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NO_ACTIVE_SUBSCRIPTION"))
                .andExpect(jsonPath("$.subscription").doesNotExist());
        verify(subscriptionReadService).getCurrentSubscription("creator@example.com");

        mockMvc.perform(get("/api/subscriptions/me/usage")
                        .param("userId", "999")
                        .with(user("creator@example.com").roles("USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NO_ACTIVE_SUBSCRIPTION"));
        verify(subscriptionReadService).getCurrentUsage("creator@example.com");
    }
}
