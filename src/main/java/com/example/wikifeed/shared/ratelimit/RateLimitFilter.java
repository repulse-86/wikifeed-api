package com.example.wikifeed.shared.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int PER_MINUTE = 60;
    private static final int PER_HOUR = 1200;
    private static final long IDLE_TIMEOUT_MS = Duration.ofMinutes(5).toMillis();

    private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final Map<String, Long> lastAccess = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String clientIp = getClientIp(request);
        TokenBucket bucket = buckets.computeIfAbsent(clientIp, k -> new TokenBucket(PER_MINUTE, PER_HOUR));
        lastAccess.put(clientIp, System.currentTimeMillis());

        TokenBucket.Result result = bucket.tryConsume(1);
        if (result.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        int retryAfterSeconds = result.retryAfterSeconds();
        log.warn("Rate limit exceeded for IP={}, retryAfter={}s", clientIp, retryAfterSeconds);
        reject(response, retryAfterSeconds);
    }

    private void reject(HttpServletResponse response, int retryAfterSeconds) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\":\"Too many requests\"}");
    }

    private String getClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp;
        }
        return request.getRemoteAddr();
    }

    @Scheduled(fixedDelay = 60000)
    public void cleanupIdleBuckets() {
        long now = System.currentTimeMillis();
        lastAccess.entrySet().removeIf(entry -> now - entry.getValue() > IDLE_TIMEOUT_MS);
        buckets.keySet().removeIf(k -> !lastAccess.containsKey(k));
    }

    private static class TokenBucket {
        private final long minuteCapacity;
        private final long hourCapacity;
        private final long minuteNanosPerToken;
        private final long hourNanosPerToken;

        private long minuteTokens;
        private long hourTokens;
        private long minuteLastNanos;
        private long hourLastNanos;

        TokenBucket(int perMinute, int perHour) {
            this.minuteCapacity = perMinute;
            this.hourCapacity = perHour;
            this.minuteNanosPerToken = Duration.ofMinutes(1).toNanos() / perMinute;
            this.hourNanosPerToken = Duration.ofHours(1).toNanos() / perHour;
            this.minuteTokens = perMinute;
            this.hourTokens = perHour;
            this.minuteLastNanos = System.nanoTime();
            this.hourLastNanos = System.nanoTime();
        }

        synchronized Result tryConsume(int tokens) {
            long now = System.nanoTime();

            long minuteElapsed = now - minuteLastNanos;
            minuteLastNanos = now;
            minuteTokens = Math.min(minuteCapacity, minuteTokens + minuteElapsed / minuteNanosPerToken);

            long hourElapsed = now - hourLastNanos;
            hourLastNanos = now;
            hourTokens = Math.min(hourCapacity, hourTokens + hourElapsed / hourNanosPerToken);

            if (minuteTokens >= tokens && hourTokens >= tokens) {
                minuteTokens -= tokens;
                hourTokens -= tokens;
                return Result.allowed(0);
            }

            long minuteWait = 0;
            long hourWait = 0;
            if (minuteTokens < tokens) {
                minuteWait = (tokens - minuteTokens) * minuteNanosPerToken - minuteElapsed % minuteNanosPerToken;
            }
            if (hourTokens < tokens) {
                hourWait = (tokens - hourTokens) * hourNanosPerToken - hourElapsed % hourNanosPerToken;
            }

            long waitNanos = Math.max(minuteWait, hourWait);
            int retryAfterSeconds = (int) Math.max(1, Math.ceil(waitNanos / 1_000_000_000.0));
            return Result.rejected(retryAfterSeconds);
        }

        record Result(boolean allowed, int retryAfterSeconds) {
            static Result allowed(int retryAfterSeconds) {
                return new Result(true, retryAfterSeconds);
            }

            static Result rejected(int retryAfterSeconds) {
                return new Result(false, retryAfterSeconds);
            }
        }
    }
}
