package io.github.sudhanshu.ratelimiter.core;

import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;

/**
 * Exact Sliding Window Log rate limiter tracking per-permit timestamps in a monotonic {@link ArrayDeque}.
 */
public final class SlidingWindowLogRateLimiter extends AbstractRateLimiter<Deque<Long>> {

    private final int maxRequests;
    private final long windowNanos;

    public SlidingWindowLogRateLimiter(int maxRequests, Duration window) {
        this(maxRequests, window, System::nanoTime);
    }

    public SlidingWindowLogRateLimiter(int maxRequests, Duration window, LongSupplier nanoClock) {
        super(nanoClock);
        if (maxRequests <= 0) {
            throw new IllegalArgumentException("maxRequests must be > 0");
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("window must be positive");
        }
        this.maxRequests = maxRequests;
        this.windowNanos = window.toNanos();
    }

    @Override
    public String algorithmName() {
        return "sliding-window-log";
    }

    @Override
    protected Deque<Long> createState(long nowNanos) {
        return new ArrayDeque<>();
    }

    @Override
    protected RateLimitDecision acquireFromState(Deque<Long> timestamps, int permits, long nowNanos) {
        if (permits > maxRequests) {
            return new RateLimitDecision(false, 0, maxRequests, -1, algorithmName());
        }
        synchronized (timestamps) {
            long cutoff = nowNanos - windowNanos;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.removeFirst();
            }
            if (timestamps.size() + permits <= maxRequests) {
                for (int i = 0; i < permits; i++) {
                    timestamps.addLast(nowNanos);
                }
                long remaining = maxRequests - timestamps.size();
                return new RateLimitDecision(true, remaining, maxRequests, 0, algorithmName());
            }
            long oldest = timestamps.peekFirst();
            long waitNanos = Math.max(1L, (oldest + windowNanos) - nowNanos);
            long retryAfterMillis = Math.max(1L, (long) Math.ceil(waitNanos / 1_000_000.0));
            long remaining = Math.max(0L, maxRequests - timestamps.size());
            return new RateLimitDecision(false, remaining, maxRequests, retryAfterMillis, algorithmName());
        }
    }
}
