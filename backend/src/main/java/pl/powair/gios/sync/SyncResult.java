package pl.powair.gios.sync;

public record SyncResult(
        String importRunId,
        boolean aborted,
        int stations,
        int skippedStations,
        int deactivatedStations,
        int sensorStationsOk,
        int sensorStationsFailed
) {

    static SyncResult aborted(String importRunId) {
        return new SyncResult(importRunId, true, 0, 0, 0, 0, 0);
    }
}
