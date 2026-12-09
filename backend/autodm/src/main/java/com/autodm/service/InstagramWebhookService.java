
package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;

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

                JsonNode changes = entry.path("changes");

                if (!changes.isArray()) {
                    continue;
                }

                for (JsonNode change : changes) {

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
                            || commentId == null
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

    private String readText(JsonNode node, String field) {

        JsonNode value = node.path(field);

        if (!value.isTextual()
                || value.asString().isBlank()) {

            return null;
        }

        return value.asString();
    }
}
