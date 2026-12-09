
package com.autodm.dto;

public record InstagramCommentResponse(
        String id,
        String timestamp,
        Media media,
        Author from
) {

    public record Media(
            String id
    ) {
    }

    public record Author(
            String id,
            String username
    ) {
    }
}
