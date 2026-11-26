package com.qaryati.geography;

import java.time.Duration;

/** Indirection over Thread.sleep so backoff and rate limiting are testable without waiting. */
@FunctionalInterface
interface Sleeper {
    void sleep(Duration duration) throws InterruptedException;

    Sleeper THREAD = duration -> Thread.sleep(duration);
}
