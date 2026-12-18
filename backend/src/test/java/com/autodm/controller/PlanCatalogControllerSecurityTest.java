package com.autodm.controller;

import com.autodm.config.SecurityConfig;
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

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PlanCatalogController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100"
})
class PlanCatalogControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlanManagementService planManagementService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldExposeOnlyThePublishedPlanCatalogWithoutAuthentication() throws Exception {
        when(planManagementService.listPublishedPlans()).thenReturn(List.of(
                new SubscriptionPlanResponse(
                        3L,
                        "Visible",
                        null,
                        990L,
                        "EUR",
                        BillingInterval.MONTH,
                        1,
                        true,
                        List.of()
                )
        ));

        mockMvc.perform(get("/api/plans").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Visible"))
                .andExpect(jsonPath("$[0].published").value(true));
    }
}
