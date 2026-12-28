package com.finpilot.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded, in-memory fixed-window rate limiter for authentication and AI endpoints.
 * For multi-replica deployments, supplement or replace with gateway / Redis rate limiting.
 */
public class RateLimitFilter extends OncePerRequestFilter {
    private static final long WINDOW_SECONDS = 60;
    private static final int MAX_BUCKETS = 20_000;

    private final boolean enabled;
    private final int authPerMinute;
    private final int assistantPerMinute;
    private final int copilotPerMinute;
    private final boolean trustProxy;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimitFilter(boolean enabled, int authPerMinute, int assistantPerMinute,
            int copilotPerMinute, boolean trustProxy) {
        this.enabled = enabled;
        this.authPerMinute = authPerMinute;
        this.assistantPerMinute = assistantPerMinute;
        this.copilotPerMinute = copilotPerMinute;
        this.trustProxy = trustProxy;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!enabled || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        LimitPolicy policy = policyFor(request.getMethod(), path);
        if (policy == null) {
            filterChain.doFilter(request, response);
            return;
        }

        long nowEpoch = Instant.now().getEpochSecond();
        String key = policy.scope() + ":" + subjectKey(request, policy.perUser());
        long retryAfter = checkAndConsume(key, policy.limit(), nowEpoch);
        if (retryAfter > 0) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
            response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\","
                    + "\"detail\":\"Rate limit exceeded. Please wait before trying again.\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private LimitPolicy policyFor(String method, String path) {
        if ("POST".equalsIgnoreCase(method) && ("/api/v1/auth/login".equals(path) || "/api/v1/auth/register".equals(path))) {
            return new LimitPolicy("auth", authPerMinute, false);
        }
        if ("POST".equalsIgnoreCase(method) && "/api/v1/assistant/copilot".equals(path)) {
            return new LimitPolicy("copilot", copilotPerMinute, true);
        }
        if ("POST".equalsIgnoreCase(method) && "/api/v1/assistant".equals(path)) {
            return new LimitPolicy("assistant", assistantPerMinute, true);
        }
        return null;
    }

    private String subjectKey(HttpServletRequest request, boolean perUser) {
        if (perUser) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getSubject() != null) {
                return "u:" + jwt.getSubject();
            }
        }
        if (trustProxy) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                return "ip:" + (comma >= 0 ? forwarded.substring(0, comma).trim() : forwarded.trim());
            }
        }
        return "ip:" + request.getRemoteAddr();
    }

    private long checkAndConsume(String key, int limit, long nowEpoch) {
        if (buckets.size() >= MAX_BUCKETS) {
            buckets.entrySet().removeIf(entry -> entry.getValue().windowStartEpoch + WINDOW_SECONDS <= nowEpoch);
            if (buckets.size() >= MAX_BUCKETS) {
                buckets.entrySet().stream()
                        .min(Comparator.comparingLong(entry -> entry.getValue().windowStartEpoch))
                        .ifPresent(entry -> buckets.remove(entry.getKey(), entry.getValue()));
            }
        }
        Bucket bucket = buckets.compute(key, (k, existing) -> {
            if (existing == null || existing.windowStartEpoch + WINDOW_SECONDS <= nowEpoch) {
                return new Bucket(nowEpoch, new AtomicInteger(0));
            }
            return existing;
        });
        int used = bucket.count.incrementAndGet();
        if (used > limit) {
            long remaining = (bucket.windowStartEpoch + WINDOW_SECONDS) - nowEpoch;
            return Math.max(1L, remaining);
        }
        return 0L;
    }

    private record LimitPolicy(String scope, int limit, boolean perUser) {}
    private record Bucket(long windowStartEpoch, AtomicInteger count) {}
}
