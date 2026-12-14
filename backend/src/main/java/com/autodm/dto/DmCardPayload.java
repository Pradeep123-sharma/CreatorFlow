package com.autodm.dto;

import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;

import java.net.URI;
import java.util.List;
import java.util.Locale;

public record DmCardPayload(
        DmCardTemplateType templateType,
        String title,
        String subtitle,
        String imageUrl,
        String defaultActionUrl,
        List<Button> buttons
) {

    public static final int MAX_GENERIC_TITLE_LENGTH = 80;
    public static final int MAX_BUTTON_TEXT_LENGTH = 640;
    public static final int MAX_SUBTITLE_LENGTH = 80;
    public static final int MAX_BUTTON_TITLE_LENGTH = 20;
    public static final int MAX_BUTTONS = 3;
    public static final int MAX_URL_LENGTH = 2048;
    public static final int MAX_POSTBACK_PAYLOAD_LENGTH = 1000;

    public record Button(
            DmCardButtonType buttonType,
            String title,
            String url,
            String payload
    ) {
        public Button {
            if (buttonType == null) {
                throw new IllegalArgumentException("DM card button type is required");
            }
            title = validateRequiredText(title, "DM card button title", MAX_BUTTON_TITLE_LENGTH);
            if (buttonType == DmCardButtonType.WEB_URL) {
                url = validateHttpUrl(url, "DM card button URL");
                if (payload != null && !payload.isBlank()) {
                    throw new IllegalArgumentException("WEB_URL button must not include payload");
                }
                payload = null;
            } else {
                payload = validateRequiredText(payload, "DM card button payload", MAX_POSTBACK_PAYLOAD_LENGTH);
                if (url != null && !url.isBlank()) {
                    throw new IllegalArgumentException("POSTBACK button must not include URL");
                }
                url = null;
            }
        }
    }

    public DmCardPayload {
        if (templateType == null) {
            templateType = DmCardTemplateType.GENERIC;
        }
        int maxTitleLength = templateType == DmCardTemplateType.BUTTON
                ? MAX_BUTTON_TEXT_LENGTH
                : MAX_GENERIC_TITLE_LENGTH;
        title = validateRequiredText(title, "DM card title", maxTitleLength);

        if (templateType == DmCardTemplateType.BUTTON) {
            if (subtitle != null && !subtitle.isBlank()) {
                throw new IllegalArgumentException("Button template does not support subtitle");
            }
            if (imageUrl != null && !imageUrl.isBlank()) {
                throw new IllegalArgumentException("Button template does not support image URL");
            }
            if (defaultActionUrl != null && !defaultActionUrl.isBlank()) {
                throw new IllegalArgumentException("Button template does not support default action URL");
            }
            subtitle = null;
            imageUrl = null;
            defaultActionUrl = null;
        } else {
            subtitle = validateOptionalText(subtitle, "DM card subtitle", MAX_SUBTITLE_LENGTH);
            imageUrl = validateOptionalHttpUrl(imageUrl, "DM card image URL");
            defaultActionUrl = validateOptionalHttpUrl(defaultActionUrl, "DM card default action URL");
        }

        buttons = buttons == null ? List.of() : List.copyOf(buttons);
        if (buttons.size() > MAX_BUTTONS) {
            throw new IllegalArgumentException("DM card must not exceed " + MAX_BUTTONS + " buttons");
        }
        if (templateType == DmCardTemplateType.BUTTON && buttons.isEmpty()) {
            throw new IllegalArgumentException("Button template requires at least one button");
        }
    }

    public static String validateRequiredText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        String normalized = value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters");
        }
        return normalized;
    }

    public static String validateOptionalText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters");
        }
        return normalized;
    }

    public static String validateOptionalHttpUrl(String rawUrl, String fieldName) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        return validateHttpUrl(rawUrl, fieldName);
    }

    public static String validateHttpUrl(String rawUrl, String fieldName) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        String trimmed = rawUrl.strip();
        if (trimmed.length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + MAX_URL_LENGTH + " characters");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(fieldName + " is invalid");
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || host.isBlank() || uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException(fieldName + " is invalid");
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        if (!"https".equals(lowerScheme) && !"http".equals(lowerScheme)) {
            throw new IllegalArgumentException(fieldName + " must use http or https");
        }
        return trimmed;
    }
}
