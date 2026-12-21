
package com.autodm.service;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.InstagramMessageEvent;
import com.autodm.dto.InstagramPostbackEvent;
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

    @Test
    void shouldParseMessagingPostbackEvents() {
        String payload = """
                {
                  "object": "instagram",
                  "entry": [
                    {
                      "id": "17841400000000001",
                      "time": 1796277600,
                      "messaging": [
                        {
                          "sender": { "id": "999888777" },
                          "recipient": { "id": "17841400000000001" },
                          "timestamp": 1796277600000,
                          "postback": {
                            "mid": "mid.pb123",
                            "title": "Done ✅",
                            "payload": "FOLLOW_GATE:tok123"
                          }
                        }
                      ]
                    }
                  ]
                }
                """;

        List<InstagramPostbackEvent> postbacks = webhookService.parsePostbackEvents(toBytes(payload));

        assertEquals(1, postbacks.size());
        InstagramPostbackEvent event = postbacks.get(0);
        assertEquals("17841400000000001", event.igAccountId());
        assertEquals("999888777", event.senderId());
        assertEquals("FOLLOW_GATE:tok123", event.payload());
        assertEquals("Done ✅", event.title());
        assertEquals("mid.pb123", event.messageId());
        assertTrue(webhookService.parseCommentEvents(toBytes(payload)).isEmpty());
    }

    @Test
    void shouldParseNonEchoDirectMessagesAndIgnoreEchoes() {
        String payload = """
                {
                  "object": "instagram",
                  "entry": [
                    {
                      "id": "17841400000000001",
                      "messaging": [
                        {
                          "sender": { "id": "17841400000000001" },
                          "recipient": { "id": "999888777" },
                          "timestamp": 1796277600000,
                          "message": {
                            "mid": "mid.echo",
                            "text": "Follow first",
                            "is_echo": true
                          }
                        },
                        {
                          "sender": { "id": "999888777" },
                          "recipient": { "id": "17841400000000001" },
                          "timestamp": 1796277601000,
                          "message": {
                            "mid": "mid.user1",
                            "text": "done"
                          }
                        }
                      ]
                    }
                  ]
                }
                """;

        List<InstagramMessageEvent> messages = webhookService.parseMessageEvents(toBytes(payload));

        assertEquals(1, messages.size());
        assertEquals("999888777", messages.get(0).senderId());
        assertEquals("done", messages.get(0).text());
    }

    @Test
    void routesStoryTextOnceWithStableKeyAndNormalizesMilliseconds() {
        String item = """
                {"sender":{"id":"22"},"recipient":{"id":"11"},"timestamp":1800000000123,
                 "message":{"text":"LINK","mid":"long.mid","reply_to":{"story":{"id":"33"}}}}
                """;
        String envelope = "{\"object\":\"instagram\",\"entry\":[{\"id\":\"11\",\"messaging\":[%s]}]}";
        byte[] payload = toBytes(envelope.formatted(item));
        var reply = webhookService.parseCommentEvents(payload).getFirst();
        assertEquals("33", reply.mediaId());
        assertEquals("22", reply.commenterId());
        assertEquals(1800000000L, reply.eventTimestamp());
        assertEquals(StoryReply.key("long.mid"), reply.commentId());
        assertTrue(webhookService.parseMessageEvents(payload).isEmpty());
        String changes = """
                {"object":"instagram","entry":[{"id":"11","changes":[{"field":"messages","value":%s}]}]}
                """;
        assertEquals(List.of(reply), webhookService.parseCommentEvents(toBytes(changes.formatted(item))));
        for (String invalid : List.of(item.replace("11", "99"), item.replace("22", "11"),
                item.replace("long.mid", ""), item.replace("reply_to", "other"),
                item.replace("\"mid\":", "\"is_echo\":true,\"mid\":"))) {
            assertTrue(webhookService.parseCommentEvents(toBytes(envelope.formatted(invalid))).isEmpty());
        }
    }
}
