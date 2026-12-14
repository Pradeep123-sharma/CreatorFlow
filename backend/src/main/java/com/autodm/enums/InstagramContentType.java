package com.autodm.enums;

import java.util.Locale;

public enum InstagramContentType {
    ALL,
    POST,
    REEL,
    STORY;

    public static InstagramContentType fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            return ALL;
        }
        return switch (raw.strip().toUpperCase(Locale.ROOT)) {
            case "ALL" -> ALL;
            case "POST", "POSTS", "FEED" -> POST;
            case "REEL", "REELS" -> REEL;
            case "STORY", "STORIES" -> STORY;
            default -> throw new IllegalArgumentException(
                    "Invalid content type. Allowed values: ALL, POST, REEL, STORY"
            );
        };
    }
}
