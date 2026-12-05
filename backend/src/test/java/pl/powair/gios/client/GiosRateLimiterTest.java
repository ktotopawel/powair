package pl.powair.gios.client;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class GiosRateLimiterTest {

    private static final Duration INTERVAL = Duration.ofSeconds(30);

    private long nanos = 1_000_000_000L;
    private final List<Duration> sleeps = new ArrayList<>();
    private final GiosRateLimiter limiter = new GiosRateLimiter(INTERVAL, () -> nanos, duration -> {
        sleeps.add(duration);
        nanos += duration.toNanos();
    });

    @Test
    void firstRequestDoesNotWait() {
        limiter.acquire();

        assertThat(sleeps).isEmpty();
    }

    @Test
    void waitsOnlyForTheRestOfTheInterval() {
        limiter.acquire();
        nanos += Duration.ofSeconds(12).toNanos();

        limiter.acquire();

        assertThat(sleeps).containsExactly(Duration.ofSeconds(18));
    }

    @Test
    void doesNotWaitWhenTheIntervalHasPassed() {
        limiter.acquire();
        nanos += Duration.ofSeconds(31).toNanos();

        limiter.acquire();

        assertThat(sleeps).isEmpty();
    }

    @Test
    void keepsTheIntervalAcrossManyRequests() {
        limiter.acquire();
        limiter.acquire();
        limiter.acquire();

        assertThat(sleeps).containsExactly(INTERVAL, INTERVAL);
    }

    @Test
    void worksWhenNanoTimeIsNegative() {
        nanos = Long.MIN_VALUE + 5;
        limiter.acquire();
        nanos += Duration.ofSeconds(10).toNanos();

        limiter.acquire();

        assertThat(sleeps).containsExactly(Duration.ofSeconds(20));
    }

    @Test
    void rejectsNegativeInterval() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new GiosRateLimiter(Duration.ofSeconds(-1), () -> 0L, _ -> { }));
    }
}
