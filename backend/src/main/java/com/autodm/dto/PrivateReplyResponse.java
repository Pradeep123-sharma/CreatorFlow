
package com.autodm.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PrivateReplyResponse(

        @JsonProperty("recipient_id")
        String recipientId,

        @JsonProperty("message_id")
        String messageId

) {}
