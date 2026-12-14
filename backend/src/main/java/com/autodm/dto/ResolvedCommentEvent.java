
package com.autodm.dto;

public record ResolvedCommentEvent(

        Long accountId,

        Long userId,

        InstagramCommentEvent event

) {
}
