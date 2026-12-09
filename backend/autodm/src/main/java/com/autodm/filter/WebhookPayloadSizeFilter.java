package com.autodm.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class WebhookPayloadSizeFilter
        extends OncePerRequestFilter {

    private static final String WEBHOOK_PATH =
            "/api/webhooks/instagram";

    private final int maxPayloadBytes;

    public WebhookPayloadSizeFilter(int maxPayloadBytes) {

        if (maxPayloadBytes <= 0
                || maxPayloadBytes == Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                    "Invalid webhook payload size limit"
            );
        }

        this.maxPayloadBytes = maxPayloadBytes;
    }

    @Override
    protected boolean shouldNotFilter(
            HttpServletRequest request) {

        return !"POST".equals(request.getMethod())
                || !WEBHOOK_PATH.equals(
                request.getServletPath()
        );
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {


        long contentLength =
                request.getContentLengthLong();

        if (contentLength > maxPayloadBytes) {

            rejectRequest(response);

            return;
        }


        byte[] payload = request.getInputStream()
                .readNBytes(maxPayloadBytes + 1);

        if (payload.length > maxPayloadBytes) {

            rejectRequest(response);

            return;
        }


        HttpServletRequest wrappedRequest =
                new CachedBodyRequest(request, payload);


        filterChain.doFilter(
                wrappedRequest,
                response
        );
    }

    private void rejectRequest(
            HttpServletResponse response
    ) throws IOException {

        response.setStatus(413);

        response.setContentType(
                "text/plain;charset=UTF-8"
        );

        response.setHeader(
                "Cache-Control",
                "no-store"
        );

        response.getWriter().write(
                "Webhook payload too large"
        );
    }

    private static class CachedBodyRequest
            extends HttpServletRequestWrapper {

        private final byte[] payload;

        CachedBodyRequest(
                HttpServletRequest request,
                byte[] payload
        ) {

            super(request);

            this.payload = payload;
        }

        @Override
        public ServletInputStream getInputStream() {

            ByteArrayInputStream inputStream =
                    new ByteArrayInputStream(payload);

            return new ServletInputStream() {

                @Override
                public int read() {

                    return inputStream.read();
                }

                @Override
                public int read(
                        byte[] buffer,
                        int offset,
                        int length
                ) {

                    return inputStream.read(
                            buffer,
                            offset,
                            length
                    );
                }

                @Override
                public boolean isFinished() {

                    return inputStream.available() == 0;
                }

                @Override
                public boolean isReady() {

                    return true;
                }

                @Override
                public void setReadListener(
                        ReadListener readListener
                ) {

                    throw new UnsupportedOperationException(
                            "Async reading is not supported"
                    );
                }
            };
        }

        @Override
        public BufferedReader getReader() {

            return new BufferedReader(
                    new InputStreamReader(
                            getInputStream(),
                            StandardCharsets.UTF_8
                    )
            );
        }

        @Override
        public int getContentLength() {

            return payload.length;
        }

        @Override
        public long getContentLengthLong() {

            return payload.length;
        }
    }
}
