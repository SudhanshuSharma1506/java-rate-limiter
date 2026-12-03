package io.github.sudhanshu.ratelimiter.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.sudhanshu.ratelimiter.core.RateLimiter;
import io.github.sudhanshu.ratelimiter.model.RateLimitDecision;
import io.github.sudhanshu.ratelimiter.model.RateLimiterStats;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight HTTP API server using Java 25 virtual threads and rate-limiting middleware headers.
 */
public final class RateLimitMiddlewareServer implements AutoCloseable {

    private final HttpServer server;
    private final RateLimiter rateLimiter;
    private final ExecutorService executor;

    public RateLimitMiddlewareServer(int port, RateLimiter rateLimiter) throws IOException {
        this.rateLimiter = Objects.requireNonNull(rateLimiter, "rateLimiter must not be null");
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.server.setExecutor(executor);
        registerRoutes();
    }

    private void registerRoutes() {
        server.createContext("/health", exchange ->
                sendJson(exchange, 200, "{\"status\":\"ok\"}"));

        server.createContext("/stats", exchange -> {
            RateLimiterStats s = rateLimiter.stats();
            String json = String.format(
                    "{\"algorithm\":\"%s\",\"totalRequests\":%d,\"allowedRequests\":%d,\"rejectedRequests\":%d,\"activeKeys\":%d}",
                    rateLimiter.algorithmName(), s.totalRequests(), s.allowedRequests(), s.rejectedRequests(), s.activeKeys()
            );
            sendJson(exchange, 200, json);
        });

        server.createContext("/api/", exchange -> {
            String clientKey = resolveClientKey(exchange);
            RateLimitDecision decision = rateLimiter.tryAcquire(clientKey);
            Headers headers = exchange.getResponseHeaders();
            headers.set("X-RateLimit-Limit", Long.toString(decision.limit()));
            headers.set("X-RateLimit-Remaining", Long.toString(decision.remaining()));
            headers.set("X-RateLimit-Algorithm", decision.algorithm());

            if (!decision.allowed()) {
                long retrySeconds = Math.max(1L, (decision.retryAfterMillis() + 999) / 1000);
                headers.set("Retry-After", Long.toString(retrySeconds));
                String body = String.format(
                        "{\"error\":\"rate_limit_exceeded\",\"retryAfterMs\":%d,\"clientKey\":\"%s\"}",
                        decision.retryAfterMillis(), escapeJson(clientKey)
                );
                sendJson(exchange, 429, body);
                return;
            }

            String body = String.format(
                    "{\"ok\":true,\"path\":\"%s\",\"remaining\":%d}",
                    escapeJson(exchange.getRequestURI().getPath()), decision.remaining()
            );
            sendJson(exchange, 200, body);
        });
    }

    public void start() {
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }

    private static String resolveClientKey(HttpExchange exchange) {
        String apiKey = exchange.getRequestHeaders().getFirst("X-API-Key");
        if (apiKey != null && !apiKey.isBlank()) {
            return "key:" + apiKey.trim();
        }
        return "ip:" + exchange.getRemoteAddress().getAddress().getHostAddress();
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
