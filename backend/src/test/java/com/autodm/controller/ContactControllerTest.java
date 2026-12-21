package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import com.autodm.service.ContactService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ContactController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=50",
        "app.rate-limit.auth.window-seconds=60"
})
class ContactControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ContactService contactService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void publicContactSubmissionSucceedsWithValidPayloadAndCsrf() throws Exception {
        doNothing().when(contactService).submitContactInquiry(any(), any());

        mockMvc.perform(post("/api/contact")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Aarav Sharma",
                                  "email": "aarav@example.com",
                                  "subject": "Pricing question",
                                  "message": "Hello team, I have a question about paid plans.",
                                  "website": ""
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.delivered").value(true));
    }

    @Test
    void contactSubmissionRequiresCsrfToken() throws Exception {
        mockMvc.perform(post("/api/contact")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Aarav Sharma",
                                  "email": "aarav@example.com",
                                  "subject": "Pricing question",
                                  "message": "Hello team, I have a question about paid plans."
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void contactSubmissionValidatesRequiredFields() throws Exception {
        mockMvc.perform(post("/api/contact")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "email": "invalid-email",
                                  "subject": "Hi",
                                  "message": "Short"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void contactSubmissionReturns503WhenBackendDeliveryFails() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Delivery failed"))
                .when(contactService).submitContactInquiry(any(), any());

        mockMvc.perform(post("/api/contact")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Aarav Sharma",
                                  "email": "aarav@example.com",
                                  "subject": "Pricing question",
                                  "message": "Hello team, I have a question about paid plans."
                                }
                                """))
                .andExpect(status().isServiceUnavailable());
    }
}
