package io.github.sudhanshu.ratelimiter.model;

/**
 * Snapshot of aggregate throughput and rejection counters across all tracked keys.
 */
public record RateLimiterStats(
        long totalRequests,
        long allowedRequests,
        long rejectedRequests,
        int activeKeys
) {
}
