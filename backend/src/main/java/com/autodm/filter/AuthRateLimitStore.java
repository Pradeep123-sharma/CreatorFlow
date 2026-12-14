package com.autodm.filter;


public interface AuthRateLimitStore {


    long checkAndConsume(String key, int maxRequests, long windowMillis, long nowMillis);
}
