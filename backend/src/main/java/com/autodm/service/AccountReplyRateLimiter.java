package com.autodm.service;

import com.autodm.filter.AuthRateLimitStore;
import com.autodm.filter.InMemoryAuthRateLimitStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * Enforces per-Instagram-account rate limits for outgoing replies in the background worker.
 * Reuses the shared {@link AuthRateLimitStore} (JDBC in multi-instance deployments, or in-memory).
 */
@Service
public class AccountReplyRateLimiter {

    private static final String BUCKET_PREFIX = "ig_reply:";

    private final boolean enabled;
    private final int maxRequests;
    private final long windowMillis;
    private final AuthRateLimitStore store;
    private final Clock clock;

    @Autowired
    public AccountReplyRateLimiter(
            @Value("${app.rate-limit.messaging.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.messaging.max-requests:60}") int maxRequests,
            @Value("${app.rate-limit.messaging.window-seconds:60}") int windowSeconds,
            AuthRateLimitStore store
    ) {
        this(enabled, maxRequests, windowSeconds, store, Clock.systemUTC());
    }

    AccountReplyRateLimiter(
            boolean enabled,
            int maxRequests,
            int windowSeconds,
            AuthRateLimitStore store,
            Clock clock
    ) {
        if (maxRequests <= 0 || windowSeconds <= 0) {
            throw new IllegalArgumentException("Messaging rate limit parameters must be positive");
        }
        this.enabled = enabled;
        this.maxRequests = maxRequests;
        this.windowMillis = windowSeconds * 1000L;
        this.store = store;
        this.clock = clock;
    }

    public static AccountReplyRateLimiter unlimited() {
        return new AccountReplyRateLimiter(false, 1, 60, new InMemoryAuthRateLimitStore(1), Clock.systemUTC());
    }

    /**
     * Checks and consumes one outgoing reply slot for {@code igAccountId}.
     *
     * @return {@code 0} if allowed, or the positive number of seconds until the next window opens.
     */
    public long checkAndConsume(String igAccountId) {
        if (!enabled || igAccountId == null || igAccountId.isBlank()) {
            return 0L;
        }
        return store.checkAndConsume(
                BUCKET_PREFIX + igAccountId.strip(),
                maxRequests,
                windowMillis,
                clock.millis()
        );
    }
}
