package com.autodm.filter;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;


public class InMemoryAuthRateLimitStore implements AuthRateLimitStore {

    private final Map<String, WindowCounter> buckets;

    public InMemoryAuthRateLimitStore(int maxBuckets) {
        if (maxBuckets <= 0) {
            throw new IllegalArgumentException("maxBuckets must be positive");
        }
        this.buckets = Collections.synchronizedMap(new LinkedHashMap<>(1024, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, WindowCounter> eldest) {
                return size() > maxBuckets;
            }
        });
    }

    @Override
    public long checkAndConsume(String key, int maxRequests, long windowMillis, long nowMillis) {
        synchronized (buckets) {
            WindowCounter counter = buckets.get(key);
            if (counter == null || nowMillis - counter.windowStartMillis >= windowMillis) {
                buckets.put(key, new WindowCounter(nowMillis, 1));
                return 0;
            }
            if (counter.count >= maxRequests) {
                long remainingMillis = windowMillis - (nowMillis - counter.windowStartMillis);
                return Math.max(1L, (remainingMillis + 999L) / 1000L);
            }
            counter.count++;
            return 0;
        }
    }

    private static final class WindowCounter {
        private final long windowStartMillis;
        private int count;

        private WindowCounter(long windowStartMillis, int count) {
            this.windowStartMillis = windowStartMillis;
            this.count = count;
        }
    }
}
