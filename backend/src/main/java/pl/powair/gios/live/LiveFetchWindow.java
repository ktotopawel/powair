package pl.powair.gios.live;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class LiveFetchWindow {

    static final int MARGIN_ROWS = 3;
    static final int MAX_ROWS = 72;

    private final Clock clock;

    public int rowsToFetch(Instant latestMeasuredAt) {
        if (latestMeasuredAt == null) {
            return MAX_ROWS;
        }
        long hours = Math.max(0, Duration.between(latestMeasuredAt, clock.instant()).toHours());
        return (int) Math.min(hours + MARGIN_ROWS, MAX_ROWS);
    }
}
