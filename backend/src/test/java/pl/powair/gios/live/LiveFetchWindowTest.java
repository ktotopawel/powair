package pl.powair.gios.live;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LiveFetchWindowTest {

    private static final Instant NOW = Instant.parse("2026-12-05T14:30:00Z");

    private final LiveFetchWindow window = new LiveFetchWindow(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void fetchesWholeWindowWithoutData() {
        assertThat(window.rowsToFetch(null)).isEqualTo(72);
    }

    @Test
    void addsMarginToFullHours() {
        assertThat(window.rowsToFetch(NOW.minus(Duration.ofHours(1)))).isEqualTo(4);
    }

    @Test
    void roundsPartialHoursDown() {
        assertThat(window.rowsToFetch(NOW.minus(Duration.ofMinutes(119)))).isEqualTo(4);
        assertThat(window.rowsToFetch(NOW.minus(Duration.ofMinutes(150)))).isEqualTo(5);
    }

    @Test
    void capsAtThreeDays() {
        assertThat(window.rowsToFetch(NOW.minus(Duration.ofHours(68)))).isEqualTo(71);
        assertThat(window.rowsToFetch(NOW.minus(Duration.ofHours(69)))).isEqualTo(72);
        assertThat(window.rowsToFetch(NOW.minus(Duration.ofDays(5)))).isEqualTo(72);
    }

    @Test
    void keepsMarginWhenLatestIsNowOrInFuture() {
        assertThat(window.rowsToFetch(NOW)).isEqualTo(3);
        assertThat(window.rowsToFetch(NOW.plus(Duration.ofHours(2)))).isEqualTo(3);
    }
}
