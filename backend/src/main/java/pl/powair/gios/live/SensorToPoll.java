package pl.powair.gios.live;

import java.time.Instant;

public record SensorToPoll(
        int id,
        int externalId,
        String code,
        Instant latestMeasuredAt
) {
}
