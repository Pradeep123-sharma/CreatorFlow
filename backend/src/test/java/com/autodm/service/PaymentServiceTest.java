package com.autodm.service;

import com.autodm.config.PaymentProperties;
import com.autodm.dto.CheckoutRequest;
import com.autodm.enums.PaymentProviderMode;
import com.autodm.gateway.PayUPaymentGateway;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentServiceTest {

    @Test
    void paymentConfigurationDefaultsToDisabled() {
        assertEquals(PaymentProviderMode.DISABLED, new PaymentProperties().getProvider());
        assertFalse(new PaymentProperties().isMockEnabled());
    }

    @Test
    void disabledProviderRejectsCheckoutWithoutFallingBackToMock() {
        PaymentProperties properties = new PaymentProperties();
        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(properties, persistenceService, List.of(), List.of());

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.createCheckout("creator@example.com", new CheckoutRequest(1L, "key-1"))
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void missingPayuImplementationDoesNotFallBackToMock() {
        PaymentProperties properties = new PaymentProperties();
        properties.setProvider(PaymentProviderMode.PAYU);
        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(properties, persistenceService, List.of(), List.of());

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.createCheckout("creator@example.com", new CheckoutRequest(1L, "key-1"))
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void incompletePayuConfigurationDoesNotPersistCheckoutOrFallBackToMock() {
        PaymentProperties properties = new PaymentProperties();
        properties.setProvider(PaymentProviderMode.PAYU);
        PayUPaymentGateway payuGateway =
                new PayUPaymentGateway(RestClient.create(), properties.getPayu(), new ObjectMapper());
        PaymentPersistenceService persistenceService = mock(PaymentPersistenceService.class);
        PaymentService service = new PaymentService(
                properties,
                persistenceService,
                List.of(payuGateway),
                List.of()
        );

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.createCheckout("creator@example.com", new CheckoutRequest(1L, "key-1"))
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        verifyNoInteractions(persistenceService);
    }
}
