package io.github.sudhanshu.ratelimiter.core;

import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;
import io.github.sudhanshu.ratelimiter.model.RateLimiterStats;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.LongSupplier;

/**
 * Shared base implementation managing per-key state maps, validation, clock injection, and metrics.
 */
abstract class AbstractRateLimiter<S> implements RateLimiter {

    protected final LongSupplier nanoClock;
    private final Map<String, S> statesByKey = new ConcurrentHashMap<>();
    private final LongAdder allowedCount = new LongAdder();
    private final LongAdder rejectedCount = new LongAdder();

    protected AbstractRateLimiter(LongSupplier nanoClock) {
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock must not be null");
    }

    @Override
    public final RateLimitDecision tryAcquire(String key, int permits) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("key must not be blank");
        }
        if (permits <= 0) {
            throw new IllegalArgumentException("permits must be > 0");
        }
        long nowNanos = nanoClock.getAsLong();
        S state = statesByKey.computeIfAbsent(key, ignored -> createState(nowNanos));
        RateLimitDecision decision = acquireFromState(state, permits, nowNanos);
        if (decision.allowed()) {
            allowedCount.increment();
        } else {
            rejectedCount.increment();
        }
        return decision;
    }

    @Override
    public final RateLimiterStats stats() {
        long allowed = allowedCount.sum();
        long rejected = rejectedCount.sum();
        return new RateLimiterStats(allowed + rejected, allowed, rejected, statesByKey.size());
    }

    protected abstract S createState(long nowNanos);

    protected abstract RateLimitDecision acquireFromState(S state, int permits, long nowNanos);
}
