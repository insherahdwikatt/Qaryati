package com.qaryati.config;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TokenBucketTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void allowsABurstUpToCapacityThenReportsTheWait() {
        TokenBucket bucket = new TokenBucket(3, Duration.ofSeconds(3), 0);
        assertEquals(0, bucket.tryConsume(0));
        assertEquals(0, bucket.tryConsume(0));
        assertEquals(0, bucket.tryConsume(0));
        assertEquals(SECOND, bucket.tryConsume(0), "one token refills every second");
    }

    @Test
    void refillsContinuouslyButNeverAboveCapacity() {
        TokenBucket bucket = new TokenBucket(2, Duration.ofSeconds(2), 0);
        bucket.tryConsume(0);
        bucket.tryConsume(0);
        assertEquals(0, bucket.tryConsume(SECOND));
        assertTrue(bucket.tryConsume(SECOND) > 0);
        long later = 100 * SECOND;
        assertEquals(0, bucket.tryConsume(later));
        assertEquals(0, bucket.tryConsume(later));
        assertTrue(bucket.tryConsume(later) > 0, "idle time does not accumulate beyond capacity");
    }
}
