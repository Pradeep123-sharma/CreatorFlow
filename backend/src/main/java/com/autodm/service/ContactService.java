package com.autodm.service;

import com.autodm.dto.ContactRequest;
import com.autodm.dto.EmailMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
public class ContactService {

    private final TransactionalEmailService emailService;
    private final EmailTemplateService emailTemplateService;
    private final String recipientEmail;

    public ContactService(
            TransactionalEmailService emailService,
            EmailTemplateService emailTemplateService,
            @Value("${app.contact.recipient:contact@influencenexus.in}") String recipientEmail
    ) {
        this.emailService = emailService;
        this.emailTemplateService = emailTemplateService;
        this.recipientEmail = recipientEmail == null ? "" : recipientEmail.strip();
    }

    public void submitContactInquiry(ContactRequest request, String clientIp) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Contact request is required");
        }
        // Honeypot field must remain empty for legitimate human submissions.
        if (request.website() != null && !request.website().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to process contact submission");
        }

        if (recipientEmail.isBlank() || !emailService.isRealDeliveryConfigured()) {
            log.warn("Contact inquiry rejected because real email delivery is not configured");
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Contact form email delivery is not configured right now. Please email contact@influencenexus.in or call +91 82332 23156."
            );
        }

        String fullName = normalizeSingleLine(request.fullName());
        String email = normalizeSingleLine(request.email());
        String subject = normalizeSingleLine(request.subject());
        String message = request.message() == null ? "" : request.message().strip();

        EmailMessage emailMessage = emailTemplateService.renderContactInquiry(
                recipientEmail,
                fullName,
                email,
                subject,
                message,
                clientIp
        );

        boolean delivered = emailService.send(emailMessage);
        if (!delivered) {
            log.warn("Contact inquiry delivery failed for sender={} subject=\"{}\"", email, subject);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "We could not deliver your message right now. Please email us directly at contact@influencenexus.in or call +91 82332 23156."
            );
        }
    }

    private static String normalizeSingleLine(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[\\r\\n]+", " ").strip();
    }
}
