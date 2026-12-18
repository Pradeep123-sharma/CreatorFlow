package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import com.autodm.dto.AdminOverviewResponse;
import com.autodm.dto.AdminUserResponse;
import com.autodm.entity.UserRole;
import com.autodm.service.AdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100"
})
class AdminControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminService adminService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @Test
    void shouldEnforceAuthenticationAndAdminRoleOnAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/overview").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));

        mockMvc.perform(get("/api/admin/overview")
                        .with(user("creator@example.com").roles("USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));

        when(adminService.getOverview()).thenReturn(new AdminOverviewResponse(
                10, 8, 1, 1, 5, 0, 0, 12, 9, 45, "2026-12", 1,
                Map.of("SENT", 45L),
                Map.of("PROCESSED", 45L)
        ));

        mockMvc.perform(get("/api/admin/overview")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(10))
                .andExpect(jsonPath("$.currentMonthSentDms").value(45));
        verify(adminService).verifyActiveAdmin("admin@example.com");
    }

    @Test
    void shouldRejectAnAdminWhoseDatabaseAccountHasSinceBeenSuspended() throws Exception {
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
                .when(adminService).verifyActiveAdmin("suspended@example.com");

        mockMvc.perform(get("/api/admin/overview")
                        .with(user("suspended@example.com").roles("ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        verify(adminService, never()).getOverview();
    }

    @Test
    void shouldAllowAdminMutationsWithCsrfAndRejectSuspendedAccountLogin() throws Exception {
        when(adminService.updateUserRole(5L, UserRole.ADMIN, "admin@example.com"))
                .thenReturn(new AdminUserResponse(
                        5L, "creator@example.com", "ADMIN", true,
                        Instant.parse("2026-12-15T10:00:00Z"),
                        false, null, null, 1L, 10L,
                        Instant.parse("2026-12-10T10:00:00Z")
                ));

        mockMvc.perform(patch("/api/admin/users/5/role")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role": "ADMIN"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(post("/api/admin/webhooks/9/retry")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Webhook event queued for retry"));
        verify(adminService).retryFailedWebhookEvent(9L, "admin@example.com");

        when(userDetailsService.loadUserByUsername("suspended@example.com"))
                .thenReturn(User.builder()
                        .username("suspended@example.com")
                        .password(passwordEncoder.encode("StrongPassword123!"))
                        .accountLocked(true)
                        .roles("USER")
                        .build());

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .accept(MediaType.APPLICATION_JSON)
                        .param("username", "suspended@example.com")
                        .param("password", "StrongPassword123!"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
    }
}
