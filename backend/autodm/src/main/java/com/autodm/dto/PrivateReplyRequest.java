
package com.autodm.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PrivateReplyRequest(

        Recipient recipient,

        Message message

) {

    public record Recipient(

            @JsonProperty("comment_id")
            String commentId

    ) {}

    public record Message(

            String text

    ) {}

    public static PrivateReplyRequest of(
            String commentId,
            String replyMessage
    ) {

        if (commentId == null || commentId.isBlank()) {
            throw new IllegalArgumentException(
                    "Comment ID is required"
            );
        }

        if (replyMessage == null || replyMessage.isBlank()) {
            throw new IllegalArgumentException(
                    "Reply message is required"
            );
        }

        return new PrivateReplyRequest(
                new Recipient(commentId),
                new Message(replyMessage)
        );
    }
}
