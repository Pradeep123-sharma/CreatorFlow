package com.autodm.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.*;

class OAuthStateServiceTest {

    @Test
    void shouldGenerateHmacSignedStateAndRejectTamperingOrReplay() {
        OAuthStateService service = new OAuthStateService("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        MockHttpSession session = new MockHttpSession();

        String state = service.generateState(session, "creator@example.com");
        assertEquals(3, state.split("\\.").length);


        assertFalse(service.validateState(session, state, "other@example.com"));


        assertFalse(service.validateState(session, state + "x", "creator@example.com"));


        assertTrue(service.validateState(session, state, "creator@example.com"));
        assertFalse(service.validateState(session, state, "creator@example.com"));
    }

    @Test
    void shouldResolvePendingStateWithoutSessionForCrossOriginCallbackAndRejectReplay() {
        OAuthStateService service = new OAuthStateService("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        MockHttpSession session = new MockHttpSession();

        String state = service.generateState(session, "creator@example.com", "http://localhost:5173");

        assertTrue(service.validateAndResolveState(null, state, "other@example.com").isEmpty());

        var resolved = service.validateAndResolveState(null, state, null);
        assertTrue(resolved.isPresent());
        assertEquals("creator@example.com", resolved.get().email());
        assertEquals("http://localhost:5173", resolved.get().returnFrontendUrl());

        assertTrue(service.validateAndResolveState(null, state, null).isEmpty());
    }
}
