package io.github.sudhanshu.ratelimiter;

import io.github.sudhanshu.ratelimiter.core.LeakyBucketRateLimiter;
import io.github.sudhanshu.ratelimiter.core.RateLimiter;
import io.github.sudhanshu.ratelimiter.core.SlidingWindowLogRateLimiter;
import io.github.sudhanshu.ratelimiter.core.TokenBucketRateLimiter;
import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static io.github.sudhanshu.ratelimiter.Assertions.assertEquals;
import static io.github.sudhanshu.ratelimiter.Assertions.assertFalse;
import static io.github.sudhanshu.ratelimiter.Assertions.assertTrue;

final class RateLimiterTests {

    void tokenBucketRefillsAndIsolatesKeys() {
        AtomicLong clock = new AtomicLong(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 2.0, clock::get);

        assertTrue(limiter.tryAcquire("ip:1").allowed(), "req 1 allowed");
        assertTrue(limiter.tryAcquire("ip:1").allowed(), "req 2 allowed");
        assertTrue(limiter.tryAcquire("ip:1").allowed(), "req 3 allowed");

        RateLimitDecision rejected = limiter.tryAcquire("ip:1");
        assertFalse(rejected.allowed(), "req 4 rejected");
        assertEquals(500L, rejected.retryAfterMillis(), "0.5s needed for 1 token at 2/s");

        // Independent key has full capacity
        assertTrue(limiter.tryAcquire("ip:2").allowed(), "other key isolated");

        // Advance 1 second -> +2 tokens
        clock.addAndGet(1_000_000_000L);
        assertTrue(limiter.tryAcquire("ip:1", 2).allowed(), "2 tokens refilled after 1s");
        assertFalse(limiter.tryAcquire("ip:1").allowed(), "empty again");
    }

    void slidingWindowExpiresOldTimestampsExactly() {
        AtomicLong clock = new AtomicLong(0L);
        SlidingWindowLogRateLimiter limiter = new SlidingWindowLogRateLimiter(2, Duration.ofSeconds(5), clock::get);

        assertTrue(limiter.tryAcquire("u1").allowed(), "t=0 req 1");
        clock.addAndGet(2_000_000_000L); // t=2s
        assertTrue(limiter.tryAcquire("u1").allowed(), "t=2s req 2");

        RateLimitDecision blocked = limiter.tryAcquire("u1");
        assertFalse(blocked.allowed(), "t=2s req 3 blocked");
        assertEquals(3000L, blocked.retryAfterMillis(), "oldest at t=0 expires at t=5s -> 3000ms wait");

        clock.addAndGet(3_000_000_000L); // t=5s -> t=0 entry expired
        assertTrue(limiter.tryAcquire("u1").allowed(), "t=5s req allowed after window slide");
    }

    void leakyBucketDrainsAtConstantRate() {
        AtomicLong clock = new AtomicLong(0L);
        LeakyBucketRateLimiter limiter = new LeakyBucketRateLimiter(3, 1.0, clock::get);

        assertTrue(limiter.tryAcquire("svc", 3).allowed(), "fills bucket to capacity 3");
        RateLimitDecision overflow = limiter.tryAcquire("svc");
        assertFalse(overflow.allowed(), "overflow rejected");
        assertEquals(1000L, overflow.retryAfterMillis(), "1s to drain 1 unit at 1/s");

        clock.addAndGet(2_000_000_000L); // drains 2 units -> waterLevel=1
        assertTrue(limiter.tryAcquire("svc", 2).allowed(), "2 units available after 2s leak");
    }

    void concurrentBurstEnforcesExactPermitCap() throws Exception {
        AtomicLong frozenClock = new AtomicLong(1_000_000_000L);
        List<RateLimiter> limiters = List.of(
                new TokenBucketRateLimiter(25, 10.0, frozenClock::get),
                new SlidingWindowLogRateLimiter(25, Duration.ofSeconds(10), frozenClock::get),
                new LeakyBucketRateLimiter(25, 10.0, frozenClock::get)
        );

        for (RateLimiter limiter : limiters) {
            int threads = 16;
            int perThread = 5; // 80 total concurrent attempts against cap 25
            CountDownLatch startGate = new CountDownLatch(1);
            AtomicInteger allowed = new AtomicInteger();

            try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
                List<Future<?>> futures = new ArrayList<>();
                for (int t = 0; t < threads; t++) {
                    futures.add(pool.submit(() -> {
                        startGate.await();
                        for (int i = 0; i < perThread; i++) {
                            if (limiter.tryAcquire("shared-tenant").allowed()) {
                                allowed.incrementAndGet();
                            }
                        }
                        return null;
                    }));
                }
                startGate.countDown();
                for (Future<?> f : futures) {
                    f.get();
                }
            }

            assertEquals(25, allowed.get(), limiter.algorithmName() + " must allow exactly 25 concurrent permits");
            assertEquals(55L, limiter.stats().rejectedRequests(), limiter.algorithmName() + " rejected count");
        }
    }
}
