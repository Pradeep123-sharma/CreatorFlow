package com.autodm.service;

import com.autodm.dto.EmailMessage;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TransactionalEmailAndTemplateTest {

    @Test
    void shouldRenderAndEscapeTokenExpiryAndMonthlyUsageTemplates() {
        var templates = new EmailTemplateService("https://app.autodm.test/");

        EmailMessage expiryEmail = templates.renderTokenExpiryWarning(
                "owner@example.com",
                "creator_<script>",
                4,
                Instant.parse("2026-12-15T12:00:00Z"),
                "Meta HTTP 400"
        );
        assertEquals(EmailTemplateService.TEMPLATE_TOKEN_EXPIRY_WARNING, expiryEmail.templateName());
        assertTrue(expiryEmail.subject().contains("4 days left"));
        assertTrue(expiryEmail.htmlBody().contains("https://app.autodm.test/instagram"));
        assertTrue(expiryEmail.htmlBody().contains("15 Dec 2026, 05:30 PM IST"));
        assertFalse(expiryEmail.htmlBody().contains("<script>"));

        EmailMessage usage80 = templates.renderMonthlyUsageAlert(
                "owner@example.com", 80, 800, 1000, "2026-12"
        );
        assertEquals(EmailTemplateService.TEMPLATE_MONTHLY_USAGE_ALERT, usage80.templateName());
        assertTrue(usage80.subject().contains("80%"));
        assertTrue(usage80.htmlBody().contains("800"));
        assertTrue(usage80.htmlBody().contains("200"));
        assertTrue(usage80.htmlBody().contains("https://app.autodm.test/dashboard"));

        EmailMessage usage100 = templates.renderMonthlyUsageAlert(
                "owner@example.com", 100, 1000, 1000, "2026-12"
        );
        assertTrue(usage100.subject().contains("1000/1000"));
        assertTrue(usage100.htmlBody().contains("100% Limit Reached"));

        EmailMessage verifyEmail = templates.renderEmailVerification(
                "owner@example.com", "tok_abc123", 1440, "https://ignored.test"
        );
        assertEquals(EmailTemplateService.TEMPLATE_EMAIL_VERIFICATION, verifyEmail.templateName());
        assertTrue(verifyEmail.htmlBody().contains("https://app.autodm.test/verify-email?token=tok_abc123"));
        assertTrue(verifyEmail.htmlBody().contains("24 hours"));

        var dynamicOriginTemplates = new EmailTemplateService("");
        EmailMessage resetEmail = dynamicOriginTemplates.renderPasswordReset(
                "owner@example.com", "reset_xyz", 30, "https://demo.ngrok-free.dev/"
        );
        assertEquals(EmailTemplateService.TEMPLATE_PASSWORD_RESET, resetEmail.templateName());
        assertTrue(resetEmail.htmlBody().contains("https://demo.ngrok-free.dev/reset-password?token=reset_xyz"));
        assertTrue(resetEmail.textBody().contains("30 minutes"));
    }

    @Test
    void shouldSendViaResendAndSmtpAndHandleDisabledMode() {
        EmailMessage sample = new EmailMessage(
                "user@example.com", "Test Subject", "<p>Hello</p>", "Hello", "test"
        );

        var disabled = new TransactionalEmailService(false, "log", "from@test.com", "", "", RestClient.create(), null);
        assertFalse(disabled.send(sample));

        var logOnly = new TransactionalEmailService(true, "log", "from@test.com", "", "", RestClient.create(), null);
        assertTrue(logOnly.send(sample));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.resend.test/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer re_test_key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess("{\"id\":\"email_123\"}", MediaType.APPLICATION_JSON));

        var resend = new TransactionalEmailService(
                true, "resend", "AutoDM <noreply@test.com>", "re_test_key", "https://api.resend.test",
                builder.build(), null
        );
        assertTrue(resend.send(sample));
        server.verify();

        JavaMailSender mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        var smtp = new TransactionalEmailService(
                true, "smtp", "noreply@test.com", "", "", RestClient.create(), mailSender
        );
        assertTrue(smtp.send(sample));
        verify(mailSender).send(any(MimeMessage.class));

        var prodEnv = new org.springframework.mock.env.MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        var prodLog = new TransactionalEmailService(
                true, "log", "from@test.com", "", "", RestClient.create(), null, prodEnv
        );
        assertFalse(prodLog.isRealDeliveryConfigured());
        assertFalse(prodLog.send(sample));

        var prodMock = new TransactionalEmailService(
                true, "mock", "from@test.com", "", "", RestClient.create(), null, prodEnv
        );
        assertFalse(prodMock.isRealDeliveryConfigured());
        assertFalse(prodMock.send(sample));

        assertTrue(resend.isRealDeliveryConfigured());
        assertTrue(smtp.isRealDeliveryConfigured());
    }
}
