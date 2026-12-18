package com.autodm.controller;

import com.autodm.config.SecurityConfig;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PayuCallbackController.class, PaymentController.class})
@Import(SecurityConfig.class)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.payment.provider=PAYU",
        "app.rate-limit.auth.store=memory",
        "app.rate-limit.auth.max-requests=100"
})
class PayuCallbackControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void payuCallbackAndWebhookPostEndpointsAreExemptFromAuthAndCsrf() throws Exception {
        PaymentResponse succeeded = response("txn-1", PaymentStatus.SUCCEEDED);
        when(paymentService.processPayuCallback(any(), eq("callback.success"))).thenReturn(succeeded);
        when(paymentService.processPayuCallback(any(), eq("callback.failure"))).thenReturn(response("txn-1", PaymentStatus.FAILED));
        when(paymentService.processPayuCallback(any(), eq("webhook"))).thenReturn(succeeded);

        mockMvc.perform(post("/api/payments/payu/callback/success")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("txnid", "txn-1")
                        .param("status", "success"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantTransactionId").value("txn-1"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.verified").value(true));

        mockMvc.perform(post("/api/payments/payu/callback/failure")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("txnid", "txn-1")
                        .param("status", "failure"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        mockMvc.perform(post("/api/payments/payu/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"txnid\":\"txn-1\",\"status\":\"success\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        verify(paymentService).processPayuCallback(any(), eq("callback.success"));
        verify(paymentService).processPayuCallback(any(), eq("callback.failure"));
        verify(paymentService).processPayuCallback(any(), eq("webhook"));
    }

    @Test
    void nonExemptPayuGetAndCheckoutRemainProtected() throws Exception {
        mockMvc.perform(get("/api/payments/payu/callback/success")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/payments/payu/webhook")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/payments/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":1,\"idempotencyKey\":\"k1\"}")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    private static PaymentResponse response(String txnid, PaymentStatus status) {
        return new PaymentResponse(
                1L, txnid, PaymentProvider.PAYU, status, 1299L, "INR",
                "Creator Pro", 1299L, "INR", BillingInterval.MONTH, 1,
                Instant.parse("2026-12-17T10:00:00Z"),
                status == PaymentStatus.PENDING ? null : Instant.parse("2026-12-17T10:01:00Z")
        );
    }
}
