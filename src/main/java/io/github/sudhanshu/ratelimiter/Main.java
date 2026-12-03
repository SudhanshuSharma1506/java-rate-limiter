package io.github.sudhanshu.ratelimiter;

import io.github.sudhanshu.ratelimiter.core.LeakyBucketRateLimiter;
import io.github.sudhanshu.ratelimiter.core.RateLimiter;
import io.github.sudhanshu.ratelimiter.core.SlidingWindowLogRateLimiter;
import io.github.sudhanshu.ratelimiter.core.TokenBucketRateLimiter;
import io.github.sudhanshu.ratelimiter.http.RateLimitMiddlewareServer;
import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * CLI entrypoint for comparing rate-limiting algorithms or starting the HTTP middleware demo server.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || "help".equals(args[0]) || "--help".equals(args[0])) {
            printUsage();
            return;
        }
        if ("demo".equals(args[0])) {
            runDemo();
            return;
        }
        if ("serve".equals(args[0])) {
            runServer(args);
            return;
        }
        System.err.println("Unknown command: " + args[0]);
        printUsage();
        System.exit(1);
    }

    private static void runDemo() {
        AtomicLong clockNanos = new AtomicLong(0L);
        List<RateLimiter> limiters = List.of(
                new TokenBucketRateLimiter(5, 2.0, clockNanos::get),
                new SlidingWindowLogRateLimiter(5, Duration.ofSeconds(3), clockNanos::get),
                new LeakyBucketRateLimiter(5, 2.0, clockNanos::get)
        );

        System.out.println("=== Java Rate Limiter Simulation (capacity=5, rate=2 req/s, client=user-42) ===");
        for (RateLimiter limiter : limiters) {
            clockNanos.set(0L);
            System.out.println("\nAlgorithm: " + limiter.algorithmName());
            // Burst of 7 requests at t=0
            for (int i = 1; i <= 7; i++) {
                printStep("t=0.0s req#" + i, limiter.tryAcquire("user-42"));
            }
            // Advance 1.5 seconds -> 3 tokens/leaks recovered
            clockNanos.addAndGet(1_500_000_000L);
            for (int i = 8; i <= 10; i++) {
                printStep("t=1.5s req#" + i, limiter.tryAcquire("user-42"));
            }
            System.out.println("  Stats: " + limiter.stats());
        }
    }

    private static void printStep(String label, RateLimitDecision d) {
        System.out.printf("  %-14s -> %-8s remaining=%d retryAfterMs=%d%n",
                label, d.allowed() ? "ALLOWED" : "LIMITED", d.remaining(), d.retryAfterMillis());
    }

    private static void runServer(String[] args) throws Exception {
        String algorithm = "token";
        int capacity = 10;
        double rate = 5.0;
        int port = 8080;

        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--algorithm" -> algorithm = args[++i];
                case "--capacity" -> capacity = Integer.parseInt(args[++i]);
                case "--rate" -> rate = Double.parseDouble(args[++i]);
                case "--port" -> port = Integer.parseInt(args[++i]);
                default -> throw new IllegalArgumentException("Unknown option: " + args[i]);
            }
        }

        RateLimiter limiter = switch (algorithm) {
            case "sliding" -> new SlidingWindowLogRateLimiter(capacity, Duration.ofSeconds(Math.max(1, (long) Math.ceil(capacity / rate))));
            case "leaky" -> new LeakyBucketRateLimiter(capacity, rate);
            default -> new TokenBucketRateLimiter(capacity, rate);
        };

        try (RateLimitMiddlewareServer server = new RateLimitMiddlewareServer(port, limiter)) {
            server.start();
            System.out.printf("RateLimitMiddlewareServer listening on http://127.0.0.1:%d (%s, capacity=%d, rate=%.1f/s)%n",
                    server.port(), limiter.algorithmName(), capacity, rate);
            Thread.currentThread().join();
        }
    }

    private static void printUsage() {
        System.out.println("""
                java-rate-limiter — Thread-safe Rate Limiting Library & HTTP Middleware

                Usage:
                  Main demo
                  Main serve [--algorithm token|sliding|leaky] [--capacity 10] [--rate 5] [--port 8080]
                """);
    }
}
