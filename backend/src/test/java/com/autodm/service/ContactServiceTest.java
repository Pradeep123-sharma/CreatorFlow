package com.autodm.service;

import com.autodm.dto.ContactRequest;
import com.autodm.dto.EmailMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ContactServiceTest {

    @Test
    void submitContactInquirySendsEscapedEmailToConfiguredRecipient() {
        TransactionalEmailService emailService = mock(TransactionalEmailService.class);
        EmailTemplateService templateService = new EmailTemplateService("https://influexa.example.com");
        when(emailService.isRealDeliveryConfigured()).thenReturn(true);
        when(emailService.send(any(EmailMessage.class))).thenReturn(true);

        ContactService contactService = new ContactService(
                emailService,
                templateService,
                "contact@influencenexus.in"
        );

        ContactRequest request = new ContactRequest(
                "Aarav Sharma",
                "aarav@example.com",
                "Question about Pro plan",
                "Hi team, I would like to know more about Instagram Story reply limits.",
                ""
        );

        contactService.submitContactInquiry(request, "127.0.0.1");

        var captor = org.mockito.ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailService).send(captor.capture());
        EmailMessage sent = captor.getValue();
        assertEquals("contact@influencenexus.in", sent.to());
        assertEquals(EmailTemplateService.TEMPLATE_CONTACT_INQUIRY, sent.templateName());
        assertTrue(sent.subject().contains("Question about Pro plan"));
        assertTrue(sent.htmlBody().contains("Aarav Sharma"));
        assertTrue(sent.textBody().contains("aarav@example.com"));
    }

    @Test
    void submitContactInquiryRejectsHoneypotSubmissions() {
        TransactionalEmailService emailService = mock(TransactionalEmailService.class);
        EmailTemplateService templateService = new EmailTemplateService("");
        ContactService contactService = new ContactService(
                emailService,
                templateService,
                "contact@influencenexus.in"
        );

        ContactRequest botRequest = new ContactRequest(
                "Bot Name",
                "bot@example.com",
                "Spam subject",
                "Automated spam message content here.",
                "https://spam.example.com"
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> contactService.submitContactInquiry(botRequest, "127.0.0.1")
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(emailService, never()).send(any());
    }

    @Test
    void submitContactInquiryThrows503WhenEmailDeliveryFails() {
        TransactionalEmailService emailService = mock(TransactionalEmailService.class);
        EmailTemplateService templateService = new EmailTemplateService("");
        when(emailService.isRealDeliveryConfigured()).thenReturn(true);
        when(emailService.send(any(EmailMessage.class))).thenReturn(false);

        ContactService contactService = new ContactService(
                emailService,
                templateService,
                "contact@influencenexus.in"
        );

        ContactRequest request = new ContactRequest(
                "Priya Nair",
                "priya@example.com",
                "Support inquiry",
                "Testing failure handling when email provider is down.",
                null
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> contactService.submitContactInquiry(request, "127.0.0.1")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
    }

    @Test
    void submitContactInquiryRejectsLogOrUnconfiguredEmailMode() {
        TransactionalEmailService logEmailService = new TransactionalEmailService(
                true,
                "log",
                "Influexa <noreply@influencenexus.in>",
                "",
                "",
                org.springframework.web.client.RestClient.create(),
                null
        );
        EmailTemplateService templateService = new EmailTemplateService("");
        ContactService contactService = new ContactService(
                logEmailService,
                templateService,
                "contact@influencenexus.in"
        );

        ContactRequest request = new ContactRequest(
                "Priya Nair",
                "priya@example.com",
                "Support inquiry",
                "Should not report success in log mode.",
                null
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> contactService.submitContactInquiry(request, "127.0.0.1")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
    }
}
