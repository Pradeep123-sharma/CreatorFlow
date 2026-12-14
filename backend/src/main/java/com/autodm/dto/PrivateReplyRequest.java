package com.autodm.dto;

import com.autodm.enums.DmCardButtonType;
import com.autodm.enums.DmCardTemplateType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PrivateReplyRequest(

        Recipient recipient,

        Message message

) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Recipient(

            @JsonProperty("comment_id")
            String commentId,

            @JsonProperty("id")
            String id

    ) {
        public Recipient(String commentId) {
            this(commentId, null);
        }

        public static Recipient ofComment(String commentId) {
            return new Recipient(commentId, null);
        }

        public static Recipient ofUser(String recipientId) {
            return new Recipient(null, recipientId);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Message(

            String text,

            Attachment attachment

    ) {
        public Message(String text) {
            this(text, null);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Attachment(

            String type,

            TemplatePayload payload

    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TemplatePayload(

            @JsonProperty("template_type")
            String templateType,

            String text,

            List<TemplateElement> elements,

            List<TemplateButton> buttons

    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TemplateElement(

            String title,

            String subtitle,

            @JsonProperty("image_url")
            String imageUrl,

            @JsonProperty("default_action")
            DefaultAction defaultAction,

            List<TemplateButton> buttons

    ) {}

    public record DefaultAction(

            String type,

            String url

    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TemplateButton(

            String type,

            String title,

            String url,

            String payload

    ) {}

    public static PrivateReplyRequest of(
            String commentId,
            String replyMessage
    ) {
        validateRequiredId(commentId, "Comment ID is required");
        return new PrivateReplyRequest(
                Recipient.ofComment(commentId),
                buildTextMessage(replyMessage)
        );
    }

    public static PrivateReplyRequest ofCard(
            String commentId,
            DmCardPayload card
    ) {
        validateRequiredId(commentId, "Comment ID is required");
        return new PrivateReplyRequest(
                Recipient.ofComment(commentId),
                buildCardMessage(card)
        );
    }

    public static PrivateReplyRequest of(
            String commentId,
            String replyMessage,
            DmCardPayload card
    ) {
        if (card != null) {
            return ofCard(commentId, card);
        }
        return of(commentId, replyMessage);
    }

    public static PrivateReplyRequest ofUser(
            String recipientId,
            String replyMessage
    ) {
        validateRequiredId(recipientId, "Recipient ID is required");
        return new PrivateReplyRequest(
                Recipient.ofUser(recipientId),
                buildTextMessage(replyMessage)
        );
    }

    public static PrivateReplyRequest ofUserCard(
            String recipientId,
            DmCardPayload card
    ) {
        validateRequiredId(recipientId, "Recipient ID is required");
        return new PrivateReplyRequest(
                Recipient.ofUser(recipientId),
                buildCardMessage(card)
        );
    }

    public static PrivateReplyRequest ofUser(
            String recipientId,
            String replyMessage,
            DmCardPayload card
    ) {
        if (card != null) {
            return ofUserCard(recipientId, card);
        }
        return ofUser(recipientId, replyMessage);
    }

    private static void validateRequiredId(String id, String message) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    private static Message buildTextMessage(String replyMessage) {
        if (replyMessage == null || replyMessage.isBlank()) {
            throw new IllegalArgumentException("Reply message is required");
        }
        return new Message(replyMessage, null);
    }

    private static Message buildCardMessage(DmCardPayload card) {
        if (card == null) {
            throw new IllegalArgumentException("DM card payload is required");
        }

        List<TemplateButton> mappedButtons = card.buttons().stream()
                .map(btn -> new TemplateButton(
                        btn.buttonType() == DmCardButtonType.POSTBACK ? "postback" : "web_url",
                        btn.title(),
                        btn.url(),
                        btn.payload()
                ))
                .toList();

        TemplatePayload payload;
        if (card.templateType() == DmCardTemplateType.BUTTON) {
            payload = new TemplatePayload(
                    "button",
                    card.title(),
                    null,
                    mappedButtons
            );
        } else {
            DefaultAction defaultAction = card.defaultActionUrl() != null
                    ? new DefaultAction("web_url", card.defaultActionUrl())
                    : null;
            TemplateElement element = new TemplateElement(
                    card.title(),
                    card.subtitle(),
                    card.imageUrl(),
                    defaultAction,
                    mappedButtons.isEmpty() ? null : mappedButtons
            );
            payload = new TemplatePayload(
                    "generic",
                    null,
                    List.of(element),
                    null
            );
        }

        return new Message(null, new Attachment("template", payload));
    }
}
