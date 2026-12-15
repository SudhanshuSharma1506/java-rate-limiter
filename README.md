<p align="center">
  <img src="assets/banner.svg" alt="Java Rate Limiter — Thread-Safe Algorithms & HTTP Middleware" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/SudhanshuSharma1506/java-rate-limiter/actions/workflows/ci.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/SudhanshuSharma1506/java-rate-limiter/ci.yml?branch=main&style=for-the-badge&color=090C1A&labelColor=FF1E56&logo=githubactions&logoColor=white" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Java-25%20LTS-090C1A?style=for-the-badge&logo=openjdk&logoColor=00F0FF&labelColor=090C1A" alt="Java 25 LTS" />
  <img src="https://img.shields.io/badge/Dependencies-Zero-090C1A?style=for-the-badge&labelColor=FFBE0B&color=090C1A" alt="Zero Dependencies" />
  <img src="https://img.shields.io/badge/License-MIT-090C1A?style=for-the-badge&labelColor=00F0FF&color=090C1A" alt="MIT License" />
</p>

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

## HTTP Middleware Reference

### Endpoints

| Method & Path | Purpose | Response |
| :--- | :--- | :--- |
| `GET /api/*` | Rate-limited endpoint (keyed by `X-API-Key` or client IP) | `200 OK` or `429 Too Many Requests` JSON |
| `GET /health` | Service liveness check | `{"status":"ok"}` |
| `GET /stats` | Live limiter telemetry (`algorithm`, `totalRequests`, `allowedRequests`, `rejectedRequests`, `activeKeys`) | `200 OK` JSON |

### Rate-Limit Headers (`/api/*`)

| Header | Description |
| :--- | :--- |
| `X-RateLimit-Limit` | Configured bucket capacity / window limit |
| `X-RateLimit-Remaining` | Remaining permits available for the client key |
| `X-RateLimit-Algorithm` | Active limiter (`token-bucket`, `sliding-window-log`, or `leaky-bucket`) |
| `Retry-After` | Seconds until next permit (sent on `429 Too Many Requests`) |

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
