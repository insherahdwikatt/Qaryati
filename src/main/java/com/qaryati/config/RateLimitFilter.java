package com.qaryati.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import java.util.function.LongSupplier;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits login attempts per client IP and unsafe API requests per user (or IP when anonymous).
 * Registered inside the security chain right after the security context is loaded, so it runs
 * before CSRF checks and before the BCrypt work of authentication. Rejections are 429
 * ProblemDetails with Retry-After. Buckets live in a bounded in-memory Caffeine cache, so
 * limits are per application instance.
 */
final class RateLimitFilter extends OncePerRequestFilter {
    static final String LOGIN_PATH = "/api/v1/auth/login";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final RateLimitProperties limits;
    private final SecurityProblemSupport problems;
    private final LongSupplier clock;
    private final Cache<String, TokenBucket> buckets;

    RateLimitFilter(RateLimitProperties limits, SecurityProblemSupport problems, LongSupplier clock) {
        this.limits = limits;
        this.problems = problems;
        this.clock = clock;
        Duration idle = limits.loginPeriod().compareTo(limits.writePeriod()) > 0 ? limits.loginPeriod() : limits.writePeriod();
        this.buckets = Caffeine.newBuilder().maximumSize(100_000).expireAfterAccess(idle.multipliedBy(2)).build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !limits.enabled() || SAFE_METHODS.contains(request.getMethod()) || !path(request).startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long waitNanos = (LOGIN_PATH.equals(path(request))|| "/api/v1/auth/register".equals(path(request)))
                ? consume("login:" + request.getRemoteAddr(), limits.loginCapacity(), limits.loginPeriod())
                : consume("write:" + writer(request), limits.writeCapacity(), limits.writePeriod());
        if (waitNanos > 0) {
            long seconds = Math.max(1, (waitNanos + 999_999_999L) / 1_000_000_000L);
            response.setHeader("Retry-After", Long.toString(seconds));
            problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Retry later.");
            return;
        }
        chain.doFilter(request, response);
    }

    private long consume(String key, int capacity, Duration period) {
        long now = clock.getAsLong();
        return buckets.get(key, ignored -> new TokenBucket(capacity, period, now)).tryConsume(now);
    }

    private String writer(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            return "user:" + authentication.getName();
        }
        return "ip:" + request.getRemoteAddr();
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}
