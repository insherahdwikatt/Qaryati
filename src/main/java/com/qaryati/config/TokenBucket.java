package com.qaryati.config;

import java.time.Duration;

/** Thread-safe token bucket with continuous refill. Time is supplied by the caller (nanoseconds). */
final class TokenBucket {
    private final double capacity;
    private final double tokensPerNano;
    private double tokens;
    private long updatedAt;

    TokenBucket(int capacity, Duration period, long now) {
        this.capacity = capacity;
        this.tokensPerNano = capacity / (double) period.toNanos();
        this.tokens = capacity;
        this.updatedAt = now;
    }

    /** Consumes one token; returns 0 when allowed, otherwise the nanoseconds until one is available. */
    synchronized long tryConsume(long now) {
        if (now > updatedAt) {
            tokens = Math.min(capacity, tokens + (now - updatedAt) * tokensPerNano);
            updatedAt = now;
        }
        if (tokens >= 1) {
            tokens -= 1;
            return 0;
        }
        return (long) Math.ceil((1 - tokens) / tokensPerNano);
    }
}
