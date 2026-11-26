package com.qaryati.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Token-bucket limits: each client may burst up to {@code capacity} requests, refilled evenly
 * over {@code period}. Login is keyed by client IP; writes by authenticated username, else IP.
 */
@ConfigurationProperties("qaryati.rate-limit")
public record RateLimitProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("10") int loginCapacity,
        @DefaultValue("1m") Duration loginPeriod,
        @DefaultValue("60") int writeCapacity,
        @DefaultValue("1m") Duration writePeriod) {
    public RateLimitProperties {
        if (loginCapacity < 1 || writeCapacity < 1) throw new IllegalArgumentException("Rate-limit capacities must be positive.");
        if (loginPeriod.isNegative() || loginPeriod.isZero() || writePeriod.isNegative() || writePeriod.isZero()) {
            throw new IllegalArgumentException("Rate-limit periods must be positive.");
        }
    }
}
