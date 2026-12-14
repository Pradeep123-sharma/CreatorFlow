package com.autodm.controller;

import com.autodm.dto.InstagramCommentEvent;
import com.autodm.dto.InstagramMessageEvent;
import com.autodm.dto.InstagramPostbackEvent;
import com.autodm.dto.ResolvedCommentEvent;

import com.autodm.service.FollowGateService;
import com.autodm.service.InstagramWebhookService;
import com.autodm.service.WebhookSignatureService;
import com.autodm.service.InstagramAccountResolver;
import com.autodm.service.InstagramWebhookEventService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
@RequestMapping("/api/webhooks/instagram")
public class InstagramWebhookController {

    private static final Logger log =
            LoggerFactory.getLogger(
                    InstagramWebhookController.class
            );

    private final String verifyToken;

    private final WebhookSignatureService signatureService;

    private final InstagramWebhookService webhookService;

    private final InstagramAccountResolver accountResolver;

    private final InstagramWebhookEventService eventService;

    private final FollowGateService followGateService;

    public InstagramWebhookController(
            @Value("${meta.webhook.verify-token}")
            String verifyToken,
            WebhookSignatureService signatureService,
            InstagramWebhookService webhookService,
            InstagramAccountResolver accountResolver,
            InstagramWebhookEventService eventService
    ) {
        this(verifyToken, signatureService, webhookService, accountResolver, eventService, null);
    }

    @Autowired
    public InstagramWebhookController(
            @Value("${meta.webhook.verify-token}")
            String verifyToken,
            WebhookSignatureService signatureService,
            InstagramWebhookService webhookService,
            InstagramAccountResolver accountResolver,
            InstagramWebhookEventService eventService,
            FollowGateService followGateService
    ) {

        if (verifyToken == null || verifyToken.isBlank()) {

            throw new IllegalArgumentException(
                    "Webhook verification token is missing"
            );
        }

        this.verifyToken = verifyToken;
        this.signatureService = signatureService;
        this.webhookService = webhookService;
        this.accountResolver = accountResolver;
        this.eventService = eventService;
        this.followGateService = followGateService;
    }


    @GetMapping
    public ResponseEntity<String> verifyWebhook(

            @RequestParam(
                    name = "hub.mode",
                    required = false
            ) String mode,

            @RequestParam(
                    name = "hub.verify_token",
                    required = false
            ) String token,

            @RequestParam(
                    name = "hub.challenge",
                    required = false
            ) String challenge
    ) {

        if (!"subscribe".equals(mode)
                || token == null
                || challenge == null
                || challenge.isBlank()) {

            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body("Invalid verification request");
        }

        boolean tokenMatches = MessageDigest.isEqual(

                verifyToken.getBytes(StandardCharsets.UTF_8),

                token.getBytes(StandardCharsets.UTF_8)
        );

        if (!tokenMatches) {

            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body("Verification failed");
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.TEXT_PLAIN)
                .body(challenge);
    }


    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> receiveWebhook(

            @RequestHeader(
                    name = "X-Hub-Signature-256",
                    required = false
            ) String signature,

            @RequestBody(required = false) byte[] payload
    ) {


        if (!signatureService.isValidSignature(
                payload, signature)) {

            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore())
                    .body("Invalid webhook signature");
        }


        if (payload == null || payload.length == 0) {

            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body("Empty webhook payload");
        }


        List<InstagramCommentEvent> events;
        List<InstagramPostbackEvent> postbackEvents;
        List<InstagramMessageEvent> messageEvents;

        try {

            events = webhookService.parseCommentEvents(
                    payload
            );
            postbackEvents = webhookService.parsePostbackEvents(
                    payload
            );
            messageEvents = webhookService.parseMessageEvents(
                    payload
            );

        } catch (IllegalArgumentException ex) {

            log.warn("Invalid Instagram webhook payload");

            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body("Invalid webhook payload");
        }

        try {


            List<ResolvedCommentEvent> resolvedEvents =
                    accountResolver.resolveEvents(events);


            eventService.storeEvents(resolvedEvents);

            if (followGateService != null && !postbackEvents.isEmpty()) {
                for (InstagramPostbackEvent postback : postbackEvents) {
                    try {
                        String outcome = followGateService.handlePostbackEvent(postback);
                        log.info("Processed Instagram postback igAccountId={} outcome={}",
                                postback.igAccountId(), outcome);
                    } catch (RuntimeException postbackEx) {
                        log.warn("Postback handling failed for igAccountId={}: {}",
                                postback.igAccountId(), postbackEx.getMessage());
                    }
                }
            }

            if (followGateService != null && !messageEvents.isEmpty()) {
                for (InstagramMessageEvent messageEvent : messageEvents) {
                    try {
                        String outcome = followGateService.handleMessageEvent(messageEvent);
                        log.info("Processed Instagram DM message igAccountId={} outcome={}",
                                messageEvent.igAccountId(), outcome);
                    } catch (RuntimeException messageEx) {
                        log.warn("DM message handling failed for igAccountId={}: {}",
                                messageEvent.igAccountId(), messageEx.getMessage());
                    }
                }
            }


            int ignoredEvents =
                    events.size() - resolvedEvents.size();


            log.info(
                    "Instagram webhook accepted. "
                            + "Parsed: {}, "
                            + "Resolved: {}, "
                            + "Ignored: {}, "
                            + "Postbacks: {}, "
                            + "Messages: {}",

                    events.size(),

                    resolvedEvents.size(),

                    ignoredEvents,

                    postbackEvents.size(),

                    messageEvents.size()
            );


            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .contentType(MediaType.TEXT_PLAIN)
                    .body("EVENT_RECEIVED");

        } catch (RuntimeException ex) {


            log.error(
                    "Instagram webhook processing failed. Type: {}",
                    ex.getClass().getSimpleName()
            );

            return ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .cacheControl(CacheControl.noStore())
                    .body("Webhook processing failed");
        }
    }
}
