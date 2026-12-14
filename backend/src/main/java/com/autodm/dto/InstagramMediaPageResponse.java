package com.autodm.dto;

import java.util.List;

public record InstagramMediaPageResponse(
        Long instagramAccountId,
        String igUserId,
        String username,
        String contentType,
        List<InstagramMediaItemResponse> items,
        String nextCursor,
        String previousCursor,
        boolean hasNext
) {
}
