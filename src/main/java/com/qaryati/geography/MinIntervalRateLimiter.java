package com.qaryati.geography;

import com.qaryati.shared.ServiceUnavailableException;
import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Process-wide spacing of outbound requests (Nominatim allows at most 1 request/second).
 * Callers reserve the next free slot and wait for it; if the queue would make a caller wait
 * longer than {@code maxWait}, the call fails fast with 503 instead of piling up threads.
 */
final class MinIntervalRateLimiter {
    private final long intervalNanos;
    private final long maxWaitNanos;
    private final LongSupplier clock;
    private final Sleeper sleeper;
    private long nextFree = Long.MIN_VALUE;

    MinIntervalRateLimiter(Duration interval, Duration maxWait, LongSupplier clock, Sleeper sleeper) {
        this.intervalNanos = interval.toNanos();
        this.maxWaitNanos = maxWait.toNanos();
        this.clock = clock;
        this.sleeper = sleeper;
    }

    void acquire() {
        long wait;
        synchronized (this) {
            long now = clock.getAsLong();
            long slot = nextFree == Long.MIN_VALUE ? now : Math.max(now, nextFree);
            wait = slot - now;
            if (wait > maxWaitNanos) {
                throw new ServiceUnavailableException("The geocoding provider is busy. Retry later.");
            }
            nextFree = slot + intervalNanos;
        }
        if (wait > 0) {
            try {
                sleeper.sleep(Duration.ofNanos(wait));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ServiceUnavailableException("The geocoding provider is temporarily unavailable.", interrupted);
            }
        }
    }
}
