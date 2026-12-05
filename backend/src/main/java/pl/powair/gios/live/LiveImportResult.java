package pl.powair.gios.live;

import java.time.Duration;
import java.util.List;

public record LiveImportResult(
        String importRunId,
        int sensors,
        int asked,
        List<Long> insertedIds,
        int manualSkipped,
        int failed,
        AbortReason abortReason,
        boolean cancelled,
        Duration duration
) {

    public enum AbortReason {
        NO_LIVE_SOURCE,
        GIOS_UNAVAILABLE,
        RAW_STORE_FAILED
    }

    public LiveImportResult {
        insertedIds = List.copyOf(insertedIds);
    }

    public boolean aborted() {
        return abortReason != null;
    }
}
