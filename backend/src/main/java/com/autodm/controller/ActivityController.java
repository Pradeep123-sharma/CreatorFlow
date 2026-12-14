package com.autodm.controller;

import com.autodm.dto.ActivityFeedResponse;
import com.autodm.enums.ActivityEventType;
import com.autodm.service.ActivityLogService;
import com.autodm.service.ActivitySseBroker;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.security.Principal;

@RestController
@RequestMapping("/api/activity")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityLogService activityLogService;
    private final ActivitySseBroker sseBroker;

    @GetMapping
    public ResponseEntity<ActivityFeedResponse> getFeed(
            Principal principal,
            @RequestParam(required = false) Long sinceId,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) ActivityEventType eventType,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(activityLogService.getActivityFeed(
                        principal.getName(),
                        sinceId,
                        accountId,
                        eventType,
                        limit
                ));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            Principal principal,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) ActivityEventType eventType,
            @RequestParam(defaultValue = "30") int limit
    ) {
        Long userId = activityLogService.getUserId(principal.getName());
        ActivityFeedResponse initialSnapshot = activityLogService.getActivityFeed(
                principal.getName(),
                null,
                accountId,
                eventType,
                limit
        );
        return sseBroker.subscribe(userId, initialSnapshot);
    }
}
