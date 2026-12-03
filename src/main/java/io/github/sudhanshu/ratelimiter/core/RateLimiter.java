package io.github.sudhanshu.ratelimiter.core;

import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;
import io.github.sudhanshu.ratelimiter.model.RateLimiterStats;

/**
 * Thread-safe per-key rate limiter contract.
 */
public interface RateLimiter {

    default RateLimitDecision tryAcquire(String key) {
        return tryAcquire(key, 1);
    }

    RateLimitDecision tryAcquire(String key, int permits);

    String algorithmName();

    RateLimiterStats stats();
}
