package com.qaryati.geography;

import static org.junit.jupiter.api.Assertions.*;

import com.qaryati.shared.ServiceUnavailableException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class MinIntervalRateLimiterTest {
    final AtomicLong now = new AtomicLong(1_000_000_000L);
    final List<Duration> sleeps = new ArrayList<>();
    final MinIntervalRateLimiter limiter = new MinIntervalRateLimiter(Duration.ofSeconds(1), Duration.ofSeconds(2),
            now::get, sleeps::add);

    @Test
    void spacesRequestsAtLeastOneSecondApart() {
        limiter.acquire();
        limiter.acquire();
        limiter.acquire();
        assertEquals(List.of(Duration.ofSeconds(1), Duration.ofSeconds(2)), sleeps);
    }

    @Test
    void noWaitOnceTheIntervalHasPassed() {
        limiter.acquire();
        now.addAndGet(Duration.ofMillis(1500).toNanos());
        limiter.acquire();
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void failsFastWhenTheQueueIsTooLong() {
        limiter.acquire();
        limiter.acquire();
        limiter.acquire();
        assertThrows(ServiceUnavailableException.class, limiter::acquire, "a 3s wait exceeds the 2s maximum");
    }
}
