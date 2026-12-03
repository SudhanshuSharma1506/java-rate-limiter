package io.github.sudhanshu.ratelimiter.core;

import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;

import java.util.function.LongSupplier;

/**
 * Thread-safe Leaky Bucket rate limiter enforcing a steady outflow rate and bounded queue capacity.
 */
public final class LeakyBucketRateLimiter extends AbstractRateLimiter<LeakyBucketRateLimiter.Bucket> {

    private final long capacity;
    private final double leakPerNano;

    public LeakyBucketRateLimiter(long capacity, double leakPerSecond) {
        this(capacity, leakPerSecond, System::nanoTime);
    }

    public LeakyBucketRateLimiter(long capacity, double leakPerSecond, LongSupplier nanoClock) {
        super(nanoClock);
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be > 0");
        }
        if (leakPerSecond <= 0.0) {
            throw new IllegalArgumentException("leakPerSecond must be > 0");
        }
        this.capacity = capacity;
        this.leakPerNano = leakPerSecond / 1_000_000_000.0;
    }

    @Override
    public String algorithmName() {
        return "leaky-bucket";
    }

    @Override
    protected Bucket createState(long nowNanos) {
        return new Bucket(0.0, nowNanos);
    }

    @Override
    protected RateLimitDecision acquireFromState(Bucket bucket, int permits, long nowNanos) {
        if (permits > capacity) {
            return new RateLimitDecision(false, 0, capacity, -1, algorithmName());
        }
        synchronized (bucket) {
            long elapsed = Math.max(0L, nowNanos - bucket.lastLeakNanos);
            if (elapsed > 0) {
                bucket.waterLevel = Math.max(0.0, bucket.waterLevel - elapsed * leakPerNano);
                bucket.lastLeakNanos = nowNanos;
            }
            if (bucket.waterLevel + permits <= capacity) {
                bucket.waterLevel += permits;
                long remaining = (long) Math.floor(capacity - bucket.waterLevel);
                return new RateLimitDecision(true, remaining, capacity, 0, algorithmName());
            }
            double overflow = (bucket.waterLevel + permits) - capacity;
            long retryAfterMillis = Math.max(1L, (long) Math.ceil((overflow / leakPerNano) / 1_000_000.0));
            long remaining = Math.max(0L, (long) Math.floor(capacity - bucket.waterLevel));
            return new RateLimitDecision(false, remaining, capacity, retryAfterMillis, algorithmName());
        }
    }

    static final class Bucket {
        double waterLevel;
        long lastLeakNanos;

        Bucket(double waterLevel, long lastLeakNanos) {
            this.waterLevel = waterLevel;
            this.lastLeakNanos = lastLeakNanos;
        }
    }
}
