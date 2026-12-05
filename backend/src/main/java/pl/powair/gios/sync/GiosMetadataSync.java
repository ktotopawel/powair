package pl.powair.gios.sync;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import pl.powair.gios.client.GiosClient;
import pl.powair.gios.client.GiosRawResponse;
import pl.powair.gios.dto.GiosSensor;
import pl.powair.gios.dto.GiosSensorListResponse;
import pl.powair.gios.dto.GiosStation;
import pl.powair.gios.dto.GiosStationListResponse;
import pl.powair.gios.raw.GiosRawResponseStore;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class GiosMetadataSync {

    private final GiosClient client;
    private final GiosRawResponseStore rawStore;
    private final GiosMetadataWriter writer;
    private final JsonMapper jsonMapper;
    private final GiosSyncProperties properties;

    public SyncResult run() {
        String importRunId = UUID.randomUUID().toString();
        log.info("GIOŚ metadata sync {} started", importRunId);

        List<GiosStation> stations;
        try {
            stations = fetchAllStations(importRunId);
        } catch (RuntimeException e) {
            log.error("GIOŚ metadata sync {} aborted: station list unavailable", importRunId, e);
            return SyncResult.aborted(importRunId);
        }

        List<GiosStation> saved = upsertStations(stations);
        int skipped = stations.size() - saved.size();
        int deactivated = writer.deactivateStationsMissingFrom(stations.stream().map(GiosStation::id).toList());

        List<GiosStation> selected = selectStations(saved);
        log.info("GIOŚ metadata sync {}: {} stations, {} skipped, {} deactivated, fetching sensors of {}",
                importRunId, stations.size(), skipped, deactivated, selected.size());

        int ok = 0;
        int failed = 0;
        boolean cancelled = false;
        for (GiosStation station : selected) {
            if (Thread.currentThread().isInterrupted()) {
                cancelled = true;
                break;
            }
            if (syncSensors(station, importRunId)) {
                ok++;
            } else {
                failed++;
            }
        }

        if (cancelled) {
            log.warn("GIOŚ metadata sync {} cancelled: sensors of {} stations synced, {} failed, {} not reached",
                    importRunId, ok, failed, selected.size() - ok - failed);
        } else {
            log.info("GIOŚ metadata sync {} finished: sensors of {} stations synced, {} failed", importRunId, ok, failed);
        }
        return new SyncResult(importRunId, false, cancelled, stations.size(), skipped, deactivated, ok, failed);
    }

    private List<GiosStation> upsertStations(List<GiosStation> stations) {
        List<GiosStation> saved = new ArrayList<>();
        for (GiosStation station : stations) {
            try {
                writer.upsertStation(station);
                saved.add(station);
            } catch (DataIntegrityViolationException e) {
                log.error("Station {} ({}) skipped, it conflicts with data already in the database: {}",
                        station.id(), station.code(), e.getMostSpecificCause().getMessage());
            }
        }
        return saved;
    }

    private List<GiosStation> fetchAllStations(String importRunId) {
        List<GiosStation> stations = new ArrayList<>();
        int page = 0;
        int totalPages;
        do {
            GiosRawResponse raw = client.fetchStations(page);
            rawStore.save(raw, importRunId);
            if (!raw.isSuccess()) {
                throw new IllegalStateException("station/findAll page " + page + ": " + raw.describeFailure());
            }
            GiosStationListResponse response = jsonMapper.readValue(raw.body(), GiosStationListResponse.class);
            stations.addAll(response.stations());
            totalPages = response.totalPages();
            page++;
        } while (page < totalPages);

        if (stations.isEmpty()) {
            throw new IllegalStateException("station/findAll returned no stations");
        }
        return stations;
    }

    private List<GiosStation> selectStations(List<GiosStation> stations) {
        if (!properties.hasVoivodeshipFilter()) {
            return stations;
        }
        List<GiosStation> selected = stations.stream()
                .filter(station -> properties.voivodeship().equalsIgnoreCase(station.voivodeship()))
                .toList();
        if (selected.isEmpty()) {
            log.warn("Voivodeship filter '{}' matches no GIOŚ station", properties.voivodeship());
        }
        return selected;
    }

    private boolean syncSensors(GiosStation station, String importRunId) {
        try {
            List<GiosSensor> sensors = new ArrayList<>();
            int page = 0;
            int totalPages;
            do {
                GiosRawResponse raw = client.fetchSensors(station.id(), page);
                rawStore.save(raw, importRunId);
                if (!raw.isSuccess()) {
                    log.warn("station/sensors/{} page {}: {}, skipping station", station.id(), page, raw.describeFailure());
                    return false;
                }
                GiosSensorListResponse response = jsonMapper.readValue(raw.body(), GiosSensorListResponse.class);
                sensors.addAll(response.sensors());
                totalPages = response.totalPages();
                page++;
            } while (page < totalPages);

            List<Integer> foreignStations = sensors.stream()
                    .map(GiosSensor::stationId)
                    .filter(stationId -> stationId != station.id())
                    .distinct()
                    .toList();
            if (!foreignStations.isEmpty()) {
                log.warn("station/sensors/{} returned sensors of other stations {}, skipping station",
                        station.id(), foreignStations);
                return false;
            }

            writer.upsertPollutants(sensors);
            writer.upsertSensors(sensors);
            return true;
        } catch (RuntimeException e) {
            log.warn("Sensors of station {} skipped", station.id(), e);
            return false;
        }
    }

}
