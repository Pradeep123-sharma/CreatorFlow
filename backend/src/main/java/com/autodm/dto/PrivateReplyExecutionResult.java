
package com.autodm.dto;

public record PrivateReplyExecutionResult(
        Long eventId,
        Long deliveryId,
        String status,
        String reason
) {
}
