
package com.autodm.filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class WebhookPayloadSizeFilterTest {

    private static final int MAX_BYTES = 1048576;

    private static final String WEBHOOK_PATH =
            "/api/webhooks/instagram";

    private WebhookPayloadSizeFilter filter;

    @BeforeEach
    void setUp() {

        filter = new WebhookPayloadSizeFilter(MAX_BYTES);
    }

    private MockHttpServletRequest createRequest(
            String method,
            String path,
            byte[] payload
    ) {

        var request = new MockHttpServletRequest(
                method, path
        );

        request.setServletPath(path);

        request.setContentType("application/json");

        request.setContent(payload);

        return request;
    }

    @Test
    void shouldAllowNormalPayload() throws Exception {

        byte[] payload = "{}".getBytes(
                StandardCharsets.UTF_8
        );

        var request = createRequest(
                "POST", WEBHOOK_PATH, payload
        );

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());

        assertNotNull(chain.getRequest());
    }

    @Test
    void shouldAllowPayloadExactlyAtLimit()
            throws Exception {

        byte[] payload = new byte[MAX_BYTES];

        var request = createRequest(
                "POST", WEBHOOK_PATH, payload
        );

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());

        assertNotNull(chain.getRequest());
    }

    @Test
    void shouldRejectOversizedPayload()
            throws Exception {

        byte[] payload = new byte[MAX_BYTES + 1];

        var request = createRequest(
                "POST", WEBHOOK_PATH, payload
        );

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(413, response.getStatus());

        assertEquals(
                "Webhook payload too large",
                response.getContentAsString()
        );

        assertEquals(
                "no-store",
                response.getHeader("Cache-Control")
        );

        assertNull(chain.getRequest());
    }

    @Test
    void shouldRejectOversizedBodyWithoutContentLength()
            throws Exception {

        var request = new MockHttpServletRequest(
                "POST", WEBHOOK_PATH
        ) {

            @Override
            public int getContentLength() {
                return -1;
            }

            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };

        request.setServletPath(WEBHOOK_PATH);

        request.setContentType("application/json");

        request.setContent(new byte[MAX_BYTES + 1]);

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(413, response.getStatus());

        assertNull(chain.getRequest());
    }

    @Test
    void shouldAllowNormalBodyWithoutContentLength()
            throws Exception {

        var request = new MockHttpServletRequest(
                "POST", WEBHOOK_PATH
        ) {

            @Override
            public int getContentLength() {
                return -1;
            }

            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };

        request.setServletPath(WEBHOOK_PATH);

        request.setContentType("application/json");

        request.setContent(
                "{}".getBytes(StandardCharsets.UTF_8)
        );

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());

        assertNotNull(chain.getRequest());
    }

    @Test
    void shouldPreserveOriginalPayloadBytes()
            throws Exception {

        byte[] originalPayload = """
                {
                    "object": "instagram",
                    "text": "Hello नमस्ते"
                }
                """.getBytes(StandardCharsets.UTF_8);

        var request = createRequest(
                "POST",
                WEBHOOK_PATH,
                originalPayload
        );

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        var wrappedRequest =
                (HttpServletRequest) chain.getRequest();

        assertNotNull(wrappedRequest);

        byte[] forwardedPayload = wrappedRequest
                .getInputStream()
                .readAllBytes();

        assertArrayEquals(
                originalPayload,
                forwardedPayload
        );

        assertEquals(
                originalPayload.length,
                wrappedRequest.getContentLengthLong()
        );
    }

    @Test
    void shouldNotFilterGetWebhookRequest()
            throws Exception {

        var request = createRequest(
                "GET",
                WEBHOOK_PATH,
                new byte[0]
        );

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());

        assertSame(request, chain.getRequest());
    }

    @Test
    void shouldNotFilterOtherEndpoints()
            throws Exception {

        var request = createRequest(
                "POST",
                "/api/auth/register",
                new byte[MAX_BYTES + 1]
        );

        var response = new MockHttpServletResponse();

        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());

        assertSame(request, chain.getRequest());
    }

    @Test
    void shouldRejectInvalidSizeConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new WebhookPayloadSizeFilter(0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new WebhookPayloadSizeFilter(-1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new WebhookPayloadSizeFilter(
                        Integer.MAX_VALUE
                )
        );
    }
}
