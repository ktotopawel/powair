package pl.powair.gios.live;

import java.time.Duration;

public record ReprocessResult(
        String reprocessRunId,
        int documents,
        int rowsInserted,
        int unknownSensor,
        int failed,
        boolean aborted,
        boolean cancelled,
        Duration duration
) {
}
