package com.autodm.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthRateLimitFilterTest {

    @Test
    void shouldAllowUpToMaxRequestsThenReturn429AndResetAfterWindow() throws Exception {
        AtomicLong nowMillis = new AtomicLong(1_700_000_000_000L);
        Clock clock = new MutableClock(nowMillis);
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 2, 60, 100, clock);

        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = postRequest("/login", "10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertEquals(200, res.getStatus());
        }
        verify(chain, times(2)).doFilter(any(), any());


        MockHttpServletRequest blockedReq = postRequest("/login", "10.0.0.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, chain);
        assertEquals(429, blockedRes.getStatus());
        assertNotNull(blockedRes.getHeader("Retry-After"));
        assertTrue(blockedRes.getContentAsString().contains("Too many requests"));
        verify(chain, times(2)).doFilter(any(), any());


        MockHttpServletResponse otherIpRes = new MockHttpServletResponse();
        filter.doFilter(postRequest("/login", "10.0.0.2"), otherIpRes, chain);
        assertEquals(200, otherIpRes.getStatus());

        MockHttpServletResponse registerRes = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/register", "10.0.0.1"), registerRes, chain);
        assertEquals(200, registerRes.getStatus());


        nowMillis.addAndGet(60_000L);
        MockHttpServletResponse resetRes = new MockHttpServletResponse();
        filter.doFilter(postRequest("/login", "10.0.0.1"), resetRes, chain);
        assertEquals(200, resetRes.getStatus());
        verify(chain, times(5)).doFilter(any(), any());
    }

    @Test
    void shouldSkipNonAuthAndGetRequests() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 60);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest getLogin = new MockHttpServletRequest("GET", "/login");
        getLogin.setServletPath("/login");
        getLogin.setRemoteAddr("10.0.0.1");

        MockHttpServletRequest webhookPost = postRequest("/api/webhooks/instagram", "10.0.0.1");
        MockHttpServletRequest forgotPasswordPost = postRequest("/api/auth/forgot-password", "10.0.0.1");
        MockHttpServletRequest forgotPasswordBlocked = postRequest("/api/auth/forgot-password", "10.0.0.1");

        filter.doFilter(getLogin, new MockHttpServletResponse(), chain);
        filter.doFilter(webhookPost, new MockHttpServletResponse(), chain);
        filter.doFilter(webhookPost, new MockHttpServletResponse(), chain);
        filter.doFilter(forgotPasswordPost, new MockHttpServletResponse(), chain);
        filter.doFilter(forgotPasswordBlocked, new MockHttpServletResponse(), chain);

        verify(chain, times(4)).doFilter(any(), any());
    }

    @Test
    void shouldRejectInvalidConfig() {
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimitFilter(true, 0, 60));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimitFilter(true, 10, 0));
    }

    private static MockHttpServletRequest postRequest(String path, String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.setRemoteAddr(ip);
        return request;
    }

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;

        private MutableClock(AtomicLong millis) {
            this.millis = millis;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }

        @Override
        public long millis() {
            return millis.get();
        }
    }
}
