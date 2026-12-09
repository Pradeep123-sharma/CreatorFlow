
package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InstagramWebhookServiceTest {

    private final InstagramWebhookService webhookService =
            new InstagramWebhookService(
                    JsonMapper.builder().build()
            );

    private byte[] toBytes(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void shouldParseValidCommentEvent() {

        String payload = """
                {
                  "object": "instagram",
                  "entry": [
                    {
                      "id": "123456",
                      "time": 1796277600,
                      "changes": [
                        {
                          "field": "comments",
                          "value": {
                            "id": "comment123",
                            "text": "LINK",
                            "from": {
                              "id": "user123",
                              "username": "test_user"
                            },
                            "media": {
                              "id": "media123"
                            }
                          }
                        }
                      ]
                    }
                  ]
                }
                """;

        List<InstagramCommentEvent> events =
                webhookService.parseCommentEvents(
                        toBytes(payload)
                );

        assertEquals(1, events.size());

        InstagramCommentEvent event = events.get(0);

        assertEquals("123456", event.igAccountId());
        assertEquals("comment123", event.commentId());
        assertEquals("LINK", event.commentText());
        assertEquals("user123", event.commenterId());
        assertEquals("test_user", event.commenterUsername());
        assertEquals("media123", event.mediaId());
        assertEquals(
                Long.valueOf(1796277600L),
                event.eventTimestamp()
        );
    }

    @Test
    void shouldIgnoreNonInstagramEvents() {

        String payload = """
                {
                  "object": "page",
                  "entry": []
                }
                """;

        assertTrue(webhookService.parseCommentEvents(
                toBytes(payload)
        ).isEmpty());
    }

    @Test
    void shouldHandleEmptyEntries() {

        String payload = """
                {
                  "object": "instagram",
                  "entry": []
                }
                """;

        assertTrue(webhookService.parseCommentEvents(
                toBytes(payload)
        ).isEmpty());
    }

    @Test
    void shouldRejectInvalidJson() {

        assertThrows(
                IllegalArgumentException.class,
                () -> webhookService.parseCommentEvents(
                        toBytes("{invalid-json")
                )
        );
    }

    @Test
    void shouldRejectEmptyPayload() {

        assertThrows(
                IllegalArgumentException.class,
                () -> webhookService.parseCommentEvents(
                        new byte[0]
                )
        );
    }

    @Test
    void shouldRejectNullPayload() {

        assertThrows(
                IllegalArgumentException.class,
                () -> webhookService.parseCommentEvents(null)
        );
    }

    @Test
    void shouldRejectMissingRequiredFields() {

        String payload = """
                {
                  "object": "instagram",
                  "entry": [
                    {
                      "id": "123456",
                      "changes": [
                        {
                          "field": "comments",
                          "value": {
                            "text": "LINK"
                          }
                        }
                      ]
                    }
                  ]
                }
                """;

        assertThrows(
                IllegalArgumentException.class,
                () -> webhookService.parseCommentEvents(
                        toBytes(payload)
                )
        );
    }

    @Test
    void shouldIgnoreNonCommentEvents() {

        String payload = """
                {
                  "object": "instagram",
                  "entry": [
                    {
                      "id": "123456",
                      "changes": [
                        {
                          "field": "messages",
                          "value": {}
                        }
                      ]
                    }
                  ]
                }
                """;

        assertTrue(webhookService.parseCommentEvents(
                toBytes(payload)
        ).isEmpty());
    }

    @Test
    void shouldParseMultipleComments() {

        String payload = """
                {
                  "object": "instagram",
                  "entry": [
                    {
                      "id": "123456",
                      "changes": [
                        {
                          "field": "comments",
                          "value": {
                            "id": "comment1",
                            "text": "LINK",
                            "media": {
                              "id": "media123"
                            }
                          }
                        },
                        {
                          "field": "comments",
                          "value": {
                            "id": "comment2",
                            "text": "PRICE",
                            "media": {
                              "id": "media123"
                            }
                          }
                        }
                      ]
                    }
                  ]
                }
                """;

        List<InstagramCommentEvent> events =
                webhookService.parseCommentEvents(
                        toBytes(payload)
                );

        assertEquals(2, events.size());
        assertEquals("LINK", events.get(0).commentText());
        assertEquals("PRICE", events.get(1).commentText());
        assertNull(events.get(0).commenterId());
    }
}
