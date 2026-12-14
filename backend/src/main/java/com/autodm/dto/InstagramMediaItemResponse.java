package com.autodm.dto;

public record InstagramMediaItemResponse(
        String id,
        String contentType,
        String mediaType,
        String mediaProductType,
        String caption,
        String mediaUrl,
        String thumbnailUrl,
        String permalink,
        String timestamp,
        String username
) {
}
