package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import com.autodm.dto.PlanMetadataRequest;
import com.autodm.dto.PlanEntitlementsRequest;
import com.autodm.dto.SubscriptionPlanResponse;
import com.autodm.enums.BillingInterval;
import com.autodm.service.PlanManagementService;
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
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.http.HttpStatus;

@WebMvcTest(AdminPlanController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100"
})
class AdminPlanControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlanManagementService planManagementService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRequireAnAuthenticatedAdminToReadAllPlans() throws Exception {
        mockMvc.perform(get("/api/admin/plans").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/plans")
                        .with(user("creator@example.com").roles("USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        when(planManagementService.listAdminPlans("admin@example.com"))
                .thenReturn(List.of(plan(5L, false)));
        mockMvc.perform(get("/api/admin/plans")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].published").value(false));
        verify(planManagementService).listAdminPlans("admin@example.com");
    }

    @Test
    void shouldKeepCsrfProtectionOnAdminMutations() throws Exception {
        when(planManagementService.createDraft(any(PlanMetadataRequest.class), eq("admin@example.com")))
                .thenReturn(plan(9L, false));

        mockMvc.perform(post("/api/admin/plans")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPlanJson()))
                .andExpect(status().isForbidden());
        verify(planManagementService, never()).createDraft(any(), anyString());

        mockMvc.perform(post("/api/admin/plans")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(validPlanJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.published").value(false));
        verify(planManagementService).createDraft(any(PlanMetadataRequest.class), eq("admin@example.com"));
    }

    @Test
    void shouldValidatePlanMetadataBeforeCallingTheService() throws Exception {
        mockMvc.perform(post("/api/admin/plans")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": " ",
                                  "priceMinor": -1,
                                  "currency": "usd",
                                  "billingInterval": "FORTNIGHT",
                                  "billingIntervalCount": 0
                                }
                                """))
                .andExpect(status().isBadRequest());

        verify(planManagementService, never()).createDraft(any(), anyString());
    }

    @Test
    void shouldRejectSuspendedAdminsEvenWhenTheirSessionStillHasAdminRole() throws Exception {
        when(planManagementService.listAdminPlans("suspended@example.com"))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Active admin access required"));

        mockMvc.perform(get("/api/admin/plans")
                        .with(user("suspended@example.com").roles("ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldWirePlanDetailUpdateEntitlementPublicationAndDeleteRoutes() throws Exception {
        SubscriptionPlanResponse draft = plan(5L, false);
        SubscriptionPlanResponse published = plan(5L, true);
        when(planManagementService.getAdminPlan(5L, "admin@example.com")).thenReturn(draft);
        when(planManagementService.updatePlan(eq(5L), any(PlanMetadataRequest.class), eq("admin@example.com")))
                .thenReturn(draft);
        when(planManagementService.replaceEntitlements(
                eq(5L), any(PlanEntitlementsRequest.class), eq("admin@example.com")
        )).thenReturn(draft);
        when(planManagementService.publish(5L, "admin@example.com")).thenReturn(published);
        when(planManagementService.unpublish(5L, "admin@example.com")).thenReturn(draft);

        mockMvc.perform(get("/api/admin/plans/5")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5));
        mockMvc.perform(put("/api/admin/plans/5")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPlanJson()))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/plans/5/entitlements")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entitlements\": []}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/plans/5/publish")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true));
        mockMvc.perform(post("/api/admin/plans/5/unpublish")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(false));
        mockMvc.perform(delete("/api/admin/plans/5")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isNoContent());
    }

    private String validPlanJson() {
        return """
                {
                  "name": "Draft",
                  "description": "Unpublished draft",
                  "priceMinor": 1299,
                  "currency": "USD",
                  "billingInterval": "MONTH",
                  "billingIntervalCount": 1
                }
                """;
    }

    private SubscriptionPlanResponse plan(Long id, boolean published) {
        return new SubscriptionPlanResponse(
                id,
                "Draft",
                "Unpublished draft",
                1299L,
                "USD",
                BillingInterval.MONTH,
                1,
                published,
                List.of()
        );
    }
}
