package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import com.autodm.service.MetaComplianceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MetaComplianceController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.frontend-url=https://autodm.example.com"
})
class MetaComplianceSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MetaComplianceService complianceService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldAllowMetaCallbacksWithoutSessionOrCsrf() throws Exception {
        when(complianceService.handleDeauthorize("signed-deauth"))
                .thenReturn(new MetaComplianceService.ComplianceActionResult("deauth_123", 1, "COMPLETED"));
        when(complianceService.handleDataDeletion("signed-del"))
                .thenReturn(new MetaComplianceService.ComplianceActionResult("del_456", 1, "COMPLETED"));
        when(complianceService.getDataDeletionStatus("del_456"))
                .thenReturn(Optional.of(new MetaComplianceService.DataDeletionStatus(
                        "del_456",
                        "COMPLETED",
                        1,
                        Instant.parse("2026-12-10T00:00:00Z"),
                        Instant.parse("2026-12-10T00:00:01Z")
                )));

        mockMvc.perform(post("/api/meta/deauthorize")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("signed_request", "signed-deauth"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.confirmation_code").value("deauth_123"));

        mockMvc.perform(post("/api/meta/data-deletion")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("signed_request", "signed-del"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmation_code").value("del_456"))
                .andExpect(jsonPath("$.url").value("https://autodm.example.com/data-deletion?code=del_456"));

        mockMvc.perform(get("/api/meta/data-deletion/status")
                        .param("code", "del_456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }
}
