
package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.InstagramMessageEvent;
import com.autodm.dto.InstagramPostbackEvent;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class InstagramWebhookService {

    private final ObjectMapper objectMapper;

    public InstagramWebhookService(
            ObjectMapper objectMapper) {

        this.objectMapper = objectMapper;
    }

    public List<InstagramCommentEvent> parseCommentEvents(
            byte[] payload) {

        if (payload == null || payload.length == 0) {

            throw new IllegalArgumentException(
                    "Webhook payload is empty"
            );
        }

        List<InstagramCommentEvent> events =
                new ArrayList<>();

        try {

            JsonNode root = objectMapper.readTree(payload);

            if (root == null || !root.isObject()) {

                throw new IllegalArgumentException(
                        "Invalid webhook payload"
                );
            }

            if (!"instagram".equals(
                    readText(root, "object"))) {

                return List.of();
            }

            JsonNode entries = root.path("entry");

            if (!entries.isArray()) {

                throw new IllegalArgumentException(
                        "Invalid webhook entries"
                );
            }

            for (JsonNode entry : entries) {

                String igAccountId =
                        readText(entry, "id");

                Long timestamp = entry.path("time")
                        .isIntegralNumber()
                        ? entry.path("time").asLong()
                        : null;

                JsonNode messaging = entry.path("messaging");
                if (messaging.isArray()) {
                    for (JsonNode item : messaging) {
                        addStoryReply(events, igAccountId, item);
                    }
                }
                JsonNode changes = entry.path("changes");

                if (!changes.isArray()) {
                    continue;
                }

                for (JsonNode change : changes) {

                    if ("messages".equals(readText(change, "field"))) {
                        addStoryReply(events, igAccountId, change.path("value"));
                        continue;
                    }
                    if (!"comments".equals(
                            readText(change, "field"))) {

                        continue;
                    }

                    JsonNode value = change.path("value");

                    String commentId =
                            readText(value, "id");

                    String commentText =
                            readText(value, "text");

                    String commenterId = readText(
                            value.path("from"), "id"
                    );

                    String commenterUsername = readText(
                            value.path("from"), "username"
                    );

                    String mediaId = readText(
                            value.path("media"), "id"
                    );

                    if (igAccountId == null
                            || commentId == null || StoryReply.isStory(commentId)
                            || mediaId == null) {

                        throw new IllegalArgumentException(
                                "Required comment fields are missing"
                        );
                    }

                    events.add(new InstagramCommentEvent(
                            igAccountId,
                            commentId,
                            commentText,
                            commenterId,
                            commenterUsername,
                            mediaId,
                            timestamp
                    ));
                }
            }

            return List.copyOf(events);

        } catch (JacksonException ex) {

            throw new IllegalArgumentException(
                    "Invalid webhook JSON",
                    ex
            );
        }
    }

    public List<InstagramPostbackEvent> parsePostbackEvents(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return List.of();
        }

        List<InstagramPostbackEvent> postbacks = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(payload);
            if (root == null || !root.isObject() || !"instagram".equals(readText(root, "object"))) {
                return List.of();
            }

            JsonNode entries = root.path("entry");
            if (!entries.isArray()) {
                return List.of();
            }

            for (JsonNode entry : entries) {
                String entryAccountId = readText(entry, "id");
                JsonNode messaging = entry.path("messaging");
                if (messaging.isArray()) {
                    for (JsonNode item : messaging) {
                        JsonNode postback = item.path("postback");
                        if (!postback.isObject()) {
                            continue;
                        }

                        String postbackPayload = readText(postback, "payload");
                        if (postbackPayload == null) {
                            continue;
                        }

                        String senderId = readText(item.path("sender"), "id");
                        String recipientId = readText(item.path("recipient"), "id");
                        String igAccountId = entryAccountId != null ? entryAccountId : recipientId;
                        String title = readText(postback, "title");
                        String messageId = readText(postback, "mid");
                        Long timestamp = item.path("timestamp").isIntegralNumber()
                                ? item.path("timestamp").asLong()
                                : null;

                        if (igAccountId != null && senderId != null) {
                            postbacks.add(new InstagramPostbackEvent(
                                    igAccountId,
                                    senderId,
                                    recipientId,
                                    postbackPayload,
                                    title,
                                    messageId,
                                    timestamp
                            ));
                        }
                    }
                }

                JsonNode changes = entry.path("changes");
                if (changes.isArray()) {
                    for (JsonNode change : changes) {
                        String field = readText(change, "field");
                        if (!"messaging_postbacks".equals(field) && !"messages".equals(field)) {
                            continue;
                        }
                        JsonNode value = change.path("value");
                        JsonNode postback = value.path("postback");
                        if (!postback.isObject()) {
                            continue;
                        }
                        String postbackPayload = readText(postback, "payload");
                        String senderId = readText(value.path("sender"), "id");
                        String recipientId = readText(value.path("recipient"), "id");
                        String igAccountId = entryAccountId != null ? entryAccountId : recipientId;
                        if (postbackPayload != null && igAccountId != null && senderId != null) {
                            postbacks.add(new InstagramPostbackEvent(
                                    igAccountId,
                                    senderId,
                                    recipientId,
                                    postbackPayload,
                                    readText(postback, "title"),
                                    readText(postback, "mid"),
                                    value.path("timestamp").isIntegralNumber() ? value.path("timestamp").asLong() : null
                            ));
                        }
                    }
                }
            }

            return List.copyOf(postbacks);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Invalid webhook JSON", ex);
        }
    }

    public List<InstagramMessageEvent> parseMessageEvents(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return List.of();
        }

        List<InstagramMessageEvent> messages = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(payload);
            if (root == null || !root.isObject() || !"instagram".equals(readText(root, "object"))) {
                return List.of();
            }

            JsonNode entries = root.path("entry");
            if (!entries.isArray()) {
                return List.of();
            }

            for (JsonNode entry : entries) {
                String entryAccountId = readText(entry, "id");
                JsonNode messaging = entry.path("messaging");
                if (messaging.isArray()) {
                    for (JsonNode item : messaging) {
                        JsonNode messageNode = item.path("message");
                        if (!messageNode.isObject() || messageNode.path("is_echo").asBoolean(false)
                                || messageNode.path("reply_to").has("story")) {
                            continue;
                        }

                        String senderId = readText(item.path("sender"), "id");
                        String recipientId = readText(item.path("recipient"), "id");
                        String igAccountId = entryAccountId != null ? entryAccountId : recipientId;
                        if (igAccountId == null || senderId == null
                                || senderId.equals(igAccountId)
                                || senderId.equals(recipientId)) {
                            continue;
                        }

                        String text = readText(messageNode, "text");
                        String quickReplyPayload = readText(messageNode.path("quick_reply"), "payload");
                        boolean hasAttachments = messageNode.path("attachments").isArray()
                                && !messageNode.path("attachments").isEmpty();
                        String messageId = readText(messageNode, "mid");
                        Long timestamp = item.path("timestamp").isIntegralNumber()
                                ? item.path("timestamp").asLong()
                                : null;

                        if (text != null || quickReplyPayload != null || hasAttachments) {
                            messages.add(new InstagramMessageEvent(
                                    igAccountId,
                                    senderId,
                                    recipientId,
                                    text,
                                    quickReplyPayload,
                                    messageId,
                                    timestamp
                            ));
                        }
                    }
                }

                JsonNode changes = entry.path("changes");
                if (changes.isArray()) {
                    for (JsonNode change : changes) {
                        if (!"messages".equals(readText(change, "field"))) {
                            continue;
                        }
                        JsonNode value = change.path("value");
                        JsonNode messageNode = value.path("message");
                        if (!messageNode.isObject() || messageNode.path("is_echo").asBoolean(false)
                                || messageNode.path("reply_to").has("story")) {
                            continue;
                        }
                        String senderId = readText(value.path("sender"), "id");
                        String recipientId = readText(value.path("recipient"), "id");
                        String igAccountId = entryAccountId != null ? entryAccountId : recipientId;
                        if (igAccountId == null || senderId == null
                                || senderId.equals(igAccountId)
                                || senderId.equals(recipientId)) {
                            continue;
                        }
                        String text = readText(messageNode, "text");
                        String quickReplyPayload = readText(messageNode.path("quick_reply"), "payload");
                        boolean hasAttachments = messageNode.path("attachments").isArray()
                                && !messageNode.path("attachments").isEmpty();
                        if (text != null || quickReplyPayload != null || hasAttachments) {
                            messages.add(new InstagramMessageEvent(
                                    igAccountId,
                                    senderId,
                                    recipientId,
                                    text,
                                    quickReplyPayload,
                                    readText(messageNode, "mid"),
                                    value.path("timestamp").isIntegralNumber() ? value.path("timestamp").asLong() : null
                            ));
                        }
                    }
                }
            }

            return List.copyOf(messages);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Invalid webhook JSON", ex);
        }
    }

    private void addStoryReply(List<InstagramCommentEvent> events, String account, JsonNode item) {
        JsonNode message = item.path("message");
        JsonNode story = message.path("reply_to").path("story");
        if (!story.isObject() || message.path("is_echo").asBoolean(false)
                || message.path("is_deleted").asBoolean(false) || message.path("is_replay").asBoolean(false)) {
            return;
        }
        String media = readText(story, "id");
        if (media == null) {
            media = readText(story, "media_id");
        }
        String sender = readText(item.path("sender"), "id");
        String mid = readText(message, "mid");
        String text = readText(message, "text");
        if (account == null || !account.matches("[0-9]{1,100}")
                || !account.equals(readText(item.path("recipient"), "id"))
                || sender == null || !sender.matches("[0-9]{1,100}") || sender.equals(account)
                || media == null || !media.matches("[0-9]{1,100}") || mid == null || text == null
                || !item.path("timestamp").isIntegralNumber()) {
            return;
        }
        long timestamp = item.path("timestamp").asLong();
        events.add(new InstagramCommentEvent(account, StoryReply.key(mid), text, sender, null,
                media, timestamp > 10_000_000_000L ? timestamp / 1000 : timestamp));
    }

    private String readText(JsonNode node, String field) {

        JsonNode value = node.path(field);

        if (!value.isTextual()
                || value.asString().isBlank()) {

            return null;
        }

        return value.asString();
    }
}
