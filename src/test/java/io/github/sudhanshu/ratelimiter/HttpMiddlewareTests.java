package io.github.sudhanshu.ratelimiter;

import io.github.sudhanshu.ratelimiter.core.TokenBucketRateLimiter;
import io.github.sudhanshu.ratelimiter.http.RateLimitMiddlewareServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicLong;

import static io.github.sudhanshu.ratelimiter.Assertions.assertEquals;
import static io.github.sudhanshu.ratelimiter.Assertions.assertTrue;

final class HttpMiddlewareTests {

    void returns429AndRateLimitHeadersWhenExceeded() throws Exception {
        AtomicLong frozenClock = new AtomicLong(0L);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(2, 1.0, frozenClock::get);

        try (RateLimitMiddlewareServer server = new RateLimitMiddlewareServer(0, limiter)) {
            server.start();
            HttpClient client = HttpClient.newHttpClient();
            URI uri = URI.create("http://127.0.0.1:" + server.port() + "/api/orders");

            HttpRequest req = HttpRequest.newBuilder(uri)
                    .header("X-API-Key", "client-alpha")
                    .GET()
                    .build();

            HttpResponse<String> r1 = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, r1.statusCode(), "1st request allowed");
            assertEquals("1", r1.headers().firstValue("X-RateLimit-Remaining").orElse(""), "remaining after 1st");

            HttpResponse<String> r2 = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, r2.statusCode(), "2nd request allowed");

            HttpResponse<String> r3 = client.send(req, HttpResponse.BodyHandlers.ofString());
            assertEquals(429, r3.statusCode(), "3rd request rate limited");
            assertTrue(r3.headers().firstValue("Retry-After").isPresent(), "Retry-After header must be set");
            assertTrue(r3.body().contains("rate_limit_exceeded"), "JSON error body");
        }
    }
}
