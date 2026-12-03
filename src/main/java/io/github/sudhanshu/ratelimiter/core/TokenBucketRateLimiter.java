package io.github.sudhanshu.ratelimiter.core;

import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;

import java.util.function.LongSupplier;

/**
 * Thread-safe Token Bucket rate limiter supporting configurable burst capacity and continuous refill rate.
 */
public final class TokenBucketRateLimiter extends AbstractRateLimiter<TokenBucketRateLimiter.Bucket> {

    private final long capacity;
    private final double refillPerNano;

    public TokenBucketRateLimiter(long capacity, double refillTokensPerSecond) {
        this(capacity, refillTokensPerSecond, System::nanoTime);
    }

    public TokenBucketRateLimiter(long capacity, double refillTokensPerSecond, LongSupplier nanoClock) {
        super(nanoClock);
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be > 0");
        }
        if (refillTokensPerSecond <= 0.0) {
            throw new IllegalArgumentException("refillTokensPerSecond must be > 0");
        }
        this.capacity = capacity;
        this.refillPerNano = refillTokensPerSecond / 1_000_000_000.0;
    }

    @Override
    public String algorithmName() {
        return "token-bucket";
    }

    @Override
    protected Bucket createState(long nowNanos) {
        return new Bucket(capacity, nowNanos);
    }

    @Override
    protected RateLimitDecision acquireFromState(Bucket bucket, int permits, long nowNanos) {
        if (permits > capacity) {
            return new RateLimitDecision(false, 0, capacity, -1, algorithmName());
        }
        synchronized (bucket) {
            long elapsed = Math.max(0L, nowNanos - bucket.lastRefillNanos);
            if (elapsed > 0) {
                bucket.tokens = Math.min(capacity, bucket.tokens + elapsed * refillPerNano);
                bucket.lastRefillNanos = nowNanos;
            }
            if (bucket.tokens >= permits) {
                bucket.tokens -= permits;
                return new RateLimitDecision(true, (long) Math.floor(bucket.tokens), capacity, 0, algorithmName());
            }
            double deficit = permits - bucket.tokens;
            long retryAfterMillis = Math.max(1L, (long) Math.ceil((deficit / refillPerNano) / 1_000_000.0));
            return new RateLimitDecision(false, (long) Math.floor(bucket.tokens), capacity, retryAfterMillis, algorithmName());
        }
    }

    static final class Bucket {
        double tokens;
        long lastRefillNanos;

        Bucket(double tokens, long lastRefillNanos) {
            this.tokens = tokens;
            this.lastRefillNanos = lastRefillNanos;
        }
    }
}
