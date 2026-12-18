package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MockPaymentController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("prod")
@TestPropertySource(properties = {
        "app.payment.provider=MOCK",
        "app.payment.mock.enabled=true",
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100"
})
class MockPaymentProductionAvailabilityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void mockSimulationRoutesDoNotExistInProductionProfile() throws Exception {
        mockMvc.perform(post("/api/payments/mock/merchant-1/success")
                        .with(user("creator@example.com").roles("USER"))
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }
}
