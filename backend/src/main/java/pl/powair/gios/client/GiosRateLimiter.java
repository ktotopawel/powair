package pl.powair.gios.client;

import java.time.Duration;
import java.util.function.LongSupplier;

public class GiosRateLimiter {
    private final long minIntervalNanos;
    private final LongSupplier nanoTime;
    private final Sleeper sleeper;
    private boolean hasLastRequest;
    private long lastRequestNanos;

    public GiosRateLimiter(Duration minInterval, LongSupplier nanoTime, Sleeper sleeper) {
        if (minInterval.isNegative()) {
            throw new IllegalArgumentException("minInterval must not be negative");
        }
        this.minIntervalNanos = minInterval.toNanos();
        this.nanoTime = nanoTime;
        this.sleeper = sleeper;
    }

    public static GiosRateLimiter system(Duration minInterval) {
        return new GiosRateLimiter(minInterval, System::nanoTime, Sleeper.system());
    }

    public synchronized void acquire() {
        if (hasLastRequest) {
            long waitNanos = lastRequestNanos + minIntervalNanos - nanoTime.getAsLong();
            if (waitNanos > 0) {
                sleep(Duration.ofNanos(waitNanos));
            }
        }

        lastRequestNanos = nanoTime.getAsLong();
        hasLastRequest = true;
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
