package io.github.sudhanshu.ratelimiter.model;

/**
 * Result of a single rate-limit acquisition attempt.
 */
public record RateLimitDecision(
        boolean allowed,
        long remaining,
        long limit,
        long retryAfterMillis,
        String algorithm
) {
}
