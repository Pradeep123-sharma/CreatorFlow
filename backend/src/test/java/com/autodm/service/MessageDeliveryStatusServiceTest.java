package com.autodm.service;

import com.autodm.dto.PrivateReplyResponse;
import com.autodm.enums.QuotaReservationOutcome;
import com.autodm.repository.MessageDeliveryRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MessageDeliveryStatusServiceTest {

    private static final Long DELIVERY_ID = 1L;

    private MessageDeliveryRepository deliveryRepository;

    private MessageDeliveryStatusService service;

    @BeforeEach
    void setUp() {

        deliveryRepository =
                mock(MessageDeliveryRepository.class);

        service = new MessageDeliveryStatusService(
                deliveryRepository
        );
    }


    @Test
    void shouldMarkDeliverySent() {

        var response = new PrivateReplyResponse(
                "123456789",
                "mid.test123"
        );

        when(deliveryRepository.markDeliverySent(
                DELIVERY_ID,
                response.messageId(),
                response.recipientId()
        )).thenReturn(1);

        assertDoesNotThrow(
                () -> service.markSent(
                        DELIVERY_ID,
                        response
                )
        );

        verify(deliveryRepository).markDeliverySent(
                DELIVERY_ID,
                "mid.test123",
                "123456789"
        );
    }


    @Test
    void shouldMarkDeliveryFailed() {

        when(deliveryRepository.markDeliveryUnsuccessful(
                DELIVERY_ID,
                "FAILED",
                "META_HTTP_400"
        )).thenReturn(1);

        assertDoesNotThrow(
                () -> service.markFailed(
                        DELIVERY_ID,
                        "META_HTTP_400"
                )
        );

        verify(deliveryRepository)
                .markDeliveryUnsuccessful(
                        DELIVERY_ID,
                        "FAILED",
                        "META_HTTP_400"
                );
    }


    @Test
    void shouldMarkDeliveryUnknown() {

        when(deliveryRepository.markDeliveryUnsuccessful(
                DELIVERY_ID,
                "UNKNOWN",
                "META_DELIVERY_UNKNOWN"
        )).thenReturn(1);

        assertDoesNotThrow(
                () -> service.markUnknown(
                        DELIVERY_ID,
                        "META_DELIVERY_UNKNOWN"
                )
        );

        verify(deliveryRepository)
                .markDeliveryUnsuccessful(
                        DELIVERY_ID,
                        "UNKNOWN",
                        "META_DELIVERY_UNKNOWN"
                );
    }

    @Test
    void shouldKeepQuotaReservedForUnknownDeliveryOutcome() {
        var quotaService = mock(UsageQuotaService.class);
        service = new MessageDeliveryStatusService(deliveryRepository, null, quotaService);
        when(deliveryRepository.markDeliveryUnsuccessful(
                DELIVERY_ID,
                "UNKNOWN",
                "META_DELIVERY_UNKNOWN"
        )).thenReturn(1);
        when(quotaService.markUnknownForDelivery(DELIVERY_ID))
                .thenReturn(QuotaReservationOutcome.UNKNOWN);

        service.markUnknown(DELIVERY_ID, "META_DELIVERY_UNKNOWN");

        verify(quotaService).markUnknownForDelivery(DELIVERY_ID);
        verify(quotaService, never()).releaseForDelivery(DELIVERY_ID);
    }

    @Test
    void shouldReleaseQuotaAfterDefinitiveDeliveryFailure() {
        var quotaService = mock(UsageQuotaService.class);
        service = new MessageDeliveryStatusService(deliveryRepository, null, quotaService);
        when(deliveryRepository.markDeliveryUnsuccessful(
                DELIVERY_ID,
                "FAILED",
                "META_HTTP_400"
        )).thenReturn(1);
        when(quotaService.releaseForDelivery(DELIVERY_ID))
                .thenReturn(QuotaReservationOutcome.RELEASED);

        service.markFailed(DELIVERY_ID, "META_HTTP_400");

        verify(quotaService).releaseForDelivery(DELIVERY_ID);
    }


    @Test
    void shouldMarkDeliverySkipped() {

        when(deliveryRepository.markDeliveryUnsuccessful(
                DELIVERY_ID,
                "SKIPPED",
                "ACCESS_TOKEN_EXPIRED"
        )).thenReturn(1);

        assertDoesNotThrow(
                () -> service.markSkipped(
                        DELIVERY_ID,
                        "ACCESS_TOKEN_EXPIRED"
                )
        );

        verify(deliveryRepository)
                .markDeliveryUnsuccessful(
                        DELIVERY_ID,
                        "SKIPPED",
                        "ACCESS_TOKEN_EXPIRED"
                );
    }


    @Test
    void shouldSkipPendingDelivery() {

        when(deliveryRepository.skipPendingDelivery(
                DELIVERY_ID,
                "PRIVATE_REPLY_WINDOW_EXPIRED"
        )).thenReturn(1);

        assertDoesNotThrow(
                () -> service.skipPending(
                        DELIVERY_ID,
                        "PRIVATE_REPLY_WINDOW_EXPIRED"
                )
        );

        verify(deliveryRepository).skipPendingDelivery(
                DELIVERY_ID,
                "PRIVATE_REPLY_WINDOW_EXPIRED"
        );
    }


    @Test
    void shouldRejectNullDeliveryId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.markFailed(
                        null,
                        "META_HTTP_400"
                )
        );

        assertEquals(
                "INVALID_DELIVERY_ID",
                exception.getMessage()
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectInvalidDeliveryId() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.markUnknown(
                        0L,
                        "META_DELIVERY_UNKNOWN"
                )
        );

        assertEquals(
                "INVALID_DELIVERY_ID",
                exception.getMessage()
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectNullResponse() {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.markSent(
                        DELIVERY_ID,
                        null
                )
        );

        assertEquals(
                "DELIVERY_RESPONSE_REQUIRED",
                exception.getMessage()
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectMissingMessageId() {

        var response = new PrivateReplyResponse(
                "123456789",
                null
        );

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.markSent(
                        DELIVERY_ID,
                        response
                )
        );

        assertEquals(
                "INVALID_META_MESSAGE_ID",
                exception.getMessage()
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectMissingRecipientId() {

        var response = new PrivateReplyResponse(
                null,
                "mid.test123"
        );

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.markSent(
                        DELIVERY_ID,
                        response
                )
        );

        assertEquals(
                "INVALID_META_RECIPIENT_ID",
                exception.getMessage()
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectOversizedMessageId() {

        var response = new PrivateReplyResponse(
                "123456789",
                "a".repeat(256)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.markSent(
                        DELIVERY_ID,
                        response
                )
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectOversizedRecipientId() {

        var response = new PrivateReplyResponse(
                "1".repeat(101),
                "mid.test123"
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.markSent(
                        DELIVERY_ID,
                        response
                )
        );

        verifyNoInteractions(deliveryRepository);
    }


    @Test
    void shouldRejectNullErrorCode() {

        assertInvalidErrorCode(null);
    }


    @Test
    void shouldRejectBlankErrorCode() {

        assertInvalidErrorCode(" ");
    }


    @Test
    void shouldRejectRawErrorMessage() {

        assertInvalidErrorCode(
                "Meta request failed with sensitive details"
        );
    }


    @Test
    void shouldRejectOversizedErrorCode() {

        assertInvalidErrorCode("A".repeat(101));
    }


    @Test
    void shouldRejectUnsuccessfulSentTransition() {

        var response = new PrivateReplyResponse(
                "123456789",
                "mid.test123"
        );

        when(deliveryRepository.markDeliverySent(
                DELIVERY_ID,
                response.messageId(),
                response.recipientId()
        )).thenReturn(0);

        assertTransitionRejected(
                () -> service.markSent(
                        DELIVERY_ID,
                        response
                )
        );
    }


    @Test
    void shouldRejectUnsuccessfulFailedTransition() {

        when(deliveryRepository.markDeliveryUnsuccessful(
                DELIVERY_ID,
                "FAILED",
                "META_HTTP_400"
        )).thenReturn(0);

        assertTransitionRejected(
                () -> service.markFailed(
                        DELIVERY_ID,
                        "META_HTTP_400"
                )
        );
    }


    @Test
    void shouldRejectUnsuccessfulPendingSkip() {

        when(deliveryRepository.skipPendingDelivery(
                DELIVERY_ID,
                "EVENT_NOT_ELIGIBLE"
        )).thenReturn(0);

        assertTransitionRejected(
                () -> service.skipPending(
                        DELIVERY_ID,
                        "EVENT_NOT_ELIGIBLE"
                )
        );
    }


    @Test
    void shouldRejectMultipleUpdatedRows() {

        when(deliveryRepository.markDeliveryUnsuccessful(
                DELIVERY_ID,
                "UNKNOWN",
                "META_DELIVERY_UNKNOWN"
        )).thenReturn(2);

        assertTransitionRejected(
                () -> service.markUnknown(
                        DELIVERY_ID,
                        "META_DELIVERY_UNKNOWN"
                )
        );
    }

    @Test
    void shouldReleaseRateLimitedDelivery() {
        when(deliveryRepository.releaseRateLimitedDelivery(DELIVERY_ID)).thenReturn(1);

        assertDoesNotThrow(() -> service.releaseRateLimited(DELIVERY_ID));
        verify(deliveryRepository).releaseRateLimitedDelivery(DELIVERY_ID);

        when(deliveryRepository.releaseRateLimitedDelivery(DELIVERY_ID)).thenReturn(0);
        assertTransitionRejected(() -> service.releaseRateLimited(DELIVERY_ID));
    }

    private void assertInvalidErrorCode(String errorCode) {

        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.markFailed(
                        DELIVERY_ID,
                        errorCode
                )
        );

        assertEquals(
                "INVALID_DELIVERY_ERROR_CODE",
                exception.getMessage()
        );

        verifyNoInteractions(deliveryRepository);
    }

    private void assertTransitionRejected(Runnable action) {

        var exception = assertThrows(
                IllegalStateException.class,
                action::run
        );

        assertEquals(
                "DELIVERY_STATUS_TRANSITION_REJECTED",
                exception.getMessage()
        );
    }
}
