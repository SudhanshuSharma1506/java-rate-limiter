# Java Rate Limiter

[![CI](https://github.com/SudhanshuSharma1506/java-rate-limiter/actions/workflows/ci.yml/badge.svg)](https://github.com/SudhanshuSharma1506/java-rate-limiter/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-25%20LTS-orange)
![License](https://img.shields.io/badge/License-MIT-blue)

A zero-dependency, thread-safe **Java 25 rate-limiting library and virtual-thread HTTP middleware server** implementing three production rate-limiting algorithms behind a unified API.

---

## Implemented Algorithms

| Algorithm | Class | Characteristics | Best Fit |
| :--- | :--- | :--- | :--- |
| **Token Bucket** | `TokenBucketRateLimiter` | Allows configurable bursts up to `capacity` with smooth continuous refill | Public APIs, burst-tolerant endpoints |
| **Sliding Window Log** | `SlidingWindowLogRateLimiter` | Exact timestamp tracking (`ArrayDeque`) with zero boundary spike issues | Strict auth/OTP/payment limits |
| **Leaky Bucket** | `LeakyBucketRateLimiter` | Enforces constant outflow rate and bounded queue depth | Traffic shaping & downstream protection |

---

## Architecture

```mermaid
flowchart LR
    C["HTTP Client / Caller"] --> S["RateLimitMiddlewareServer (Virtual Threads)"]
    S --> RL["RateLimiter (AbstractRateLimiter)"]
    RL --> TB["TokenBucketRateLimiter"]
    RL --> SW["SlidingWindowLogRateLimiter"]
    RL --> LB["LeakyBucketRateLimiter"]
    RL --> D["RateLimitDecision (allowed, remaining, retryAfterMillis)"]
```

---

## Quick Start

### Run Tests & Side-by-Side Simulation

**Windows (PowerShell):**
```powershell
.\scripts\build.ps1 -RunDemo
```

**Linux / macOS:**
```bash
chmod +x scripts/build.sh
./scripts/build.sh
java -cp out/main io.github.sudhanshu.ratelimiter.Main demo
```

### Start the HTTP Middleware Server

```bash
java -cp out/main io.github.sudhanshu.ratelimiter.Main serve \
  --algorithm token \
  --capacity 10 \
  --rate 5 \
  --port 8080
```

Requests to `http://127.0.0.1:8080/api/hello` (identified by `X-API-Key` or client IP) receive standard rate-limit headers:

- `X-RateLimit-Limit`
- `X-RateLimit-Remaining`
- `X-RateLimit-Algorithm`
- `Retry-After` (with HTTP `429 Too Many Requests` when exceeded)

Also exposes `/health` and `/stats`.

---

## Library Example

```java
RateLimiter limiter = new TokenBucketRateLimiter(10, 5.0);
RateLimitDecision decision = limiter.tryAcquire("user:123");

if (!decision.allowed()) {
    System.out.println("Retry after " + decision.retryAfterMillis() + " ms");
}
```

---

## License

MIT License — see [LICENSE](LICENSE).
