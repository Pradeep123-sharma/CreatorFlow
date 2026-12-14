package com.autodm.dto;

public record EmailMessage(
        String to,
        String subject,
        String htmlBody,
        String textBody,
        String templateName
) {
}
