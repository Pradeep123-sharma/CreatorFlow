package com.autodm.controller;

import com.autodm.dto.InstagramMediaPageResponse;
import com.autodm.enums.InstagramContentType;
import com.autodm.service.InstagramContentService;
import com.autodm.service.InstagramMediaClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/instagram/accounts/{accountId}")
@RequiredArgsConstructor
public class InstagramContentController {

    private static final Set<String> UNAUTHORIZED_MESSAGES = Set.of(
            "User not found",
            "Authenticated user is required"
    );

    private final InstagramContentService contentService;

    @GetMapping("/media")
    public ResponseEntity<InstagramMediaPageResponse> getMedia(
            Principal principal,
            @PathVariable("accountId") Long accountId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String before,
            @RequestParam(defaultValue = "false") boolean refresh
    ) {
        InstagramContentType contentType = InstagramContentType.fromParam(type);
        return fetchAndRespond(principal, accountId, contentType, limit, after, before, refresh);
    }

    public ResponseEntity<InstagramMediaPageResponse> getMedia(
            Principal principal,
            Long accountId,
            String type,
            Integer limit,
            String after,
            String before
    ) {
        return getMedia(principal, accountId, type, limit, after, before, false);
    }

    @GetMapping("/posts")
    public ResponseEntity<InstagramMediaPageResponse> getPosts(
            Principal principal,
            @PathVariable("accountId") Long accountId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String before,
            @RequestParam(defaultValue = "false") boolean refresh
    ) {
        return fetchAndRespond(principal, accountId, InstagramContentType.POST, limit, after, before, refresh);
    }

    public ResponseEntity<InstagramMediaPageResponse> getPosts(
            Principal principal,
            Long accountId,
            Integer limit,
            String after,
            String before
    ) {
        return getPosts(principal, accountId, limit, after, before, false);
    }

    @GetMapping("/reels")
    public ResponseEntity<InstagramMediaPageResponse> getReels(
            Principal principal,
            @PathVariable("accountId") Long accountId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String before,
            @RequestParam(defaultValue = "false") boolean refresh
    ) {
        return fetchAndRespond(principal, accountId, InstagramContentType.REEL, limit, after, before, refresh);
    }

    public ResponseEntity<InstagramMediaPageResponse> getReels(
            Principal principal,
            Long accountId,
            Integer limit,
            String after,
            String before
    ) {
        return getReels(principal, accountId, limit, after, before, false);
    }

    @GetMapping("/stories")
    public ResponseEntity<InstagramMediaPageResponse> getStories(
            Principal principal,
            @PathVariable("accountId") Long accountId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String before,
            @RequestParam(defaultValue = "false") boolean refresh
    ) {
        return fetchAndRespond(principal, accountId, InstagramContentType.STORY, limit, after, before, refresh);
    }

    public ResponseEntity<InstagramMediaPageResponse> getStories(
            Principal principal,
            Long accountId,
            Integer limit,
            String after,
            String before
    ) {
        return getStories(principal, accountId, limit, after, before, false);
    }

    @GetMapping("/media/{mediaId}/thumbnail")
    public ResponseEntity<byte[]> getMediaThumbnail(
            Principal principal,
            @PathVariable("accountId") Long accountId,
            @PathVariable("mediaId") String mediaId
    ) {
        if (principal == null) {
            throw new IllegalArgumentException("Authenticated user is required");
        }

        InstagramMediaClient.ThumbnailPayload payload = contentService.getMediaThumbnail(
                principal.getName(),
                accountId,
                mediaId
        );

        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(payload.contentType());
        } catch (IllegalArgumentException ex) {
            mediaType = MediaType.IMAGE_JPEG;
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(mediaType)
                .body(payload.data());
    }

    private ResponseEntity<InstagramMediaPageResponse> fetchAndRespond(
            Principal principal,
            Long accountId,
            InstagramContentType contentType,
            Integer limit,
            String after,
            String before,
            boolean refresh
    ) {
        if (principal == null) {
            throw new IllegalArgumentException("Authenticated user is required");
        }

        InstagramMediaPageResponse response = contentService.getAccountMedia(
                principal.getName(),
                accountId,
                contentType,
                limit,
                after,
                before,
                refresh
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(IllegalArgumentException ex) {
        String message = (ex.getMessage() == null || ex.getMessage().isBlank())
                ? "Invalid media request"
                : ex.getMessage();

        HttpStatus status;
        if ("Instagram account not found".equals(message)) {
            status = HttpStatus.NOT_FOUND;
        } else if (UNAUTHORIZED_MESSAGES.contains(message)) {
            status = HttpStatus.UNAUTHORIZED;
        } else {
            status = HttpStatus.BAD_REQUEST;
        }

        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("message", message));
    }

    @ExceptionHandler(InstagramContentService.InstagramContentException.class)
    public ResponseEntity<Map<String, String>> handleContentException(
            InstagramContentService.InstagramContentException ex
    ) {
        return ResponseEntity.status(ex.getStatus())
                .cacheControl(CacheControl.noStore())
                .body(Map.of("message", ex.getMessage()));
    }
}
