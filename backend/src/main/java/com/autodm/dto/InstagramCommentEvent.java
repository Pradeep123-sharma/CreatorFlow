
package com.autodm.dto;

public record InstagramCommentEvent(

        String igAccountId,

        String commentId,

        String commentText,

        String commenterId,

        String commenterUsername,

        String mediaId,

        Long eventTimestamp

) {
}
