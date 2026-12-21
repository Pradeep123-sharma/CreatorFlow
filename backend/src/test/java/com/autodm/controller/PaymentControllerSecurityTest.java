package com.autodm.controller;

import com.autodm.config.SecurityConfig;
import com.autodm.dto.CheckoutRequest;
import com.autodm.dto.CheckoutResult;
import com.autodm.dto.PagedResponse;
import com.autodm.dto.PaymentResponse;
import com.autodm.enums.BillingInterval;
import com.autodm.enums.PaymentProvider;
import com.autodm.enums.PaymentStatus;
import com.autodm.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({PaymentController.class, MockPaymentController.class})
@Import(SecurityConfig.class)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.payment.provider=MOCK",
        "app.payment.mock.enabled=true",
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100"
})
class PaymentControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void checkoutRequiresAuthenticationAndCsrf() throws Exception {
        mockMvc.perform(post("/api/payments/checkout")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":7,\"idempotencyKey\":\"checkout-1\"}")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/payments/checkout")
                        .with(user("creator@example.com").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":7,\"idempotencyKey\":\"checkout-1\"}")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void checkoutUsesPrincipalAndIgnoresClientPaymentFields() throws Exception {
        PaymentResponse response = payment(11L, "merchant-11", PaymentStatus.PENDING);
        when(paymentService.createCheckout(
                "creator@example.com",
                new CheckoutRequest(7L, "checkout-1")
        )).thenReturn(new CheckoutResult(response, true));

        mockMvc.perform(post("/api/payments/checkout")
                        .with(user("creator@example.com").roles("USER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "planId": 7,
                                  "idempotencyKey": "checkout-1",
                                  "amountMinor": 1,
                                  "currency": "USD",
                                  "status": "SUCCEEDED"
                                }
                                """)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.merchantTransactionId").value("merchant-11"))
                .andExpect(jsonPath("$.amountMinor").value(1299))
                .andExpect(jsonPath("$.status").value("PENDING"));

        verify(paymentService).createCheckout(
                "creator@example.com",
                new CheckoutRequest(7L, "checkout-1")
        );
    }

    @Test
    void paymentStatusIsScopedToAuthenticatedPrincipal() throws Exception {
        when(paymentService.getPaymentStatus("creator@example.com", "merchant-11"))
                .thenReturn(payment(11L, "merchant-11", PaymentStatus.PENDING));

        mockMvc.perform(get("/api/payments/merchant-11")
                        .param("userId", "999")
                        .with(user("creator@example.com").roles("USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantTransactionId").value("merchant-11"));

        verify(paymentService).getPaymentStatus("creator@example.com", "merchant-11");
    }

    @Test
    void mockSimulationEndpointRequiresUserAndCsrf() throws Exception {
        when(paymentService.simulateSuccess("creator@example.com", "merchant-11"))
                .thenReturn(payment(11L, "merchant-11", PaymentStatus.SUCCEEDED));

        mockMvc.perform(post("/api/payments/mock/merchant-11/success")
                        .with(user("creator@example.com").roles("USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/payments/mock/merchant-11/success")
                        .with(user("creator@example.com").roles("USER"))
                        .with(csrf())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        mockMvc.perform(post("/api/payments/mock/merchant-11/success")
                        .with(csrf())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void historyRequiresAuthenticationAndIsScopedToPrincipal() throws Exception {
        mockMvc.perform(get("/api/payments/history")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        PaymentResponse receiptPayment = new PaymentResponse(
                11L,
                "merchant-11",
                PaymentProvider.PAYU,
                PaymentStatus.SUCCEEDED,
                1299L,
                "INR",
                "Creator Pro",
                1299L,
                "INR",
                BillingInterval.MONTH,
                1,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:05Z"),
                null,
                java.util.Map.of(),
                55L,
                false,
                "INF-REC-20260101-000011",
                "creator@example.com",
                Instant.parse("2026-01-01T00:00:05Z"),
                Instant.parse("2026-02-01T00:00:05Z")
        );
        when(paymentService.getPaymentHistory("creator@example.com", 1, 5))
                .thenReturn(new PagedResponse<>(List.of(receiptPayment), 1, 5, 6, 2, false, true));

        mockMvc.perform(get("/api/payments/history")
                        .param("page", "1")
                        .param("size", "5")
                        .param("userId", "999")
                        .with(user("creator@example.com").roles("USER"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].receiptNumber").value("INF-REC-20260101-000011"))
                .andExpect(jsonPath("$.content[0].billedToEmail").value("creator@example.com"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(6));

        verify(paymentService).getPaymentHistory("creator@example.com", 1, 5);
    }

    private PaymentResponse payment(Long id, String merchantId, PaymentStatus status) {
        return new PaymentResponse(
                id,
                merchantId,
                PaymentProvider.MOCK,
                status,
                1299L,
                "USD",
                "Snapshot plan",
                1299L,
                "USD",
                BillingInterval.MONTH,
                1,
                Instant.parse("2026-01-01T00:00:00Z"),
                status == PaymentStatus.PENDING ? null : Instant.parse("2026-01-01T00:00:05Z")
        );
    }
}
