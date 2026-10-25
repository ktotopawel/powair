package pl.powair.gios.client;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

public class GiosRateLimiter {
    private final Duration minInterval;
    private final Clock clock;
    private final Sleeper sleeper;
    private Instant lastRequest;

    public GiosRateLimiter(Duration minInterval, Clock clock, Sleeper sleeper) {
        if (minInterval.isNegative()) {
            throw new IllegalArgumentException("minInterval must not be negative");
        }
        this.minInterval = minInterval;
        this.clock = clock;
        this.sleeper = sleeper;
    }

    public synchronized void acquire() {
        Instant now = clock.instant();

        if (lastRequest != null) {
            Instant earliest = lastRequest.plus(minInterval);
            if (now.isBefore(earliest)) {
                sleep(Duration.between(now, earliest));
            }
        }

        lastRequest = clock.instant();
    }

    private void sleep(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for GIOŚ rate limit", e);
        }
    }
}
