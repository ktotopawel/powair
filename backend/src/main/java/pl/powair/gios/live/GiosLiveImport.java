package pl.powair.gios.live;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import pl.powair.gios.client.GiosClient;
import pl.powair.gios.client.GiosRawResponse;
import pl.powair.gios.dto.GiosErrorResponse;
import pl.powair.gios.raw.GiosRawResponseDocument;
import pl.powair.gios.raw.GiosRawResponseStore;
import pl.powair.gios.sync.GiosSyncProperties;
import pl.powair.gios.live.LiveImportResult.AbortReason;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GiosLiveImport {

    static final int MAX_CONSECUTIVE_FAILURES = 10;
    static final String MANUAL_SENSOR_ERROR = "API-ERR-100003";

    private final GiosClient client;
    private final GiosRawResponseStore rawStore;
    private final GiosLiveDataParser parser;
    private final GiosMeasurementWriter writer;
    private final LiveFetchWindow window;
    private final GiosSyncProperties syncProperties;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public LiveImportResult run() {
        String importRunId = UUID.randomUUID().toString();
        Instant startedAt = clock.instant();

        Optional<Integer> dataSourceId = writer.findLiveSourceId();
        if (dataSourceId.isEmpty()) {
            log.error("GIOŚ live import {} aborted: no data source of type live_api in the database", importRunId);
            return summarize(new LiveImportResult(importRunId, 0, 0, List.of(), 0, 0,
                    AbortReason.NO_LIVE_SOURCE, false, Duration.between(startedAt, clock.instant())));
        }

        String voivodeship = syncProperties.hasVoivodeshipFilter() ? syncProperties.voivodeship() : null;
        List<SensorToPoll> sensors = writer.findSensorsToPoll(voivodeship);
        log.info("GIOŚ live import {} started: {} sensors{}", importRunId, sensors.size(),
                voivodeship == null ? "" : " in " + voivodeship);

        int asked = 0;
        int manualSkipped = 0;
        int failed = 0;
        int consecutiveFailures = 0;
        boolean cancelled = false;
        AbortReason abortReason = null;
        List<Long> insertedIds = new ArrayList<>();

        for (SensorToPoll sensor : sensors) {
            if (Thread.currentThread().isInterrupted()) {
                cancelled = true;
                break;
            }

            int size = window.rowsToFetch(sensor.latestMeasuredAt());
            GiosRawResponse raw = client.fetchCurrentData(sensor.externalId(), size);
            asked++;

            GiosRawResponseDocument stored;
            try {
                stored = saveAndReload(raw, importRunId);
            } catch (RuntimeException e) {
                log.error("GIOŚ live import {} aborted: raw response of sensor {} could not be stored in MongoDB",
                        importRunId, sensor.externalId(), e);
                abortReason = AbortReason.RAW_STORE_FAILED;
                break;
            }

            if (stored.httpStatus() == null || stored.httpStatus() >= 500) {
                failed++;
                consecutiveFailures++;
                log.warn("GIOŚ data/getData sensor {}: {}", sensor.externalId(), stored.describeFailure());
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    log.error("GIOŚ live import {} aborted: {} failed calls in a row, GIOŚ looks unavailable",
                            importRunId, consecutiveFailures);
                    abortReason = AbortReason.GIOS_UNAVAILABLE;
                    break;
                }
                continue;
            }
            consecutiveFailures = 0;

            if (stored.isSuccess()) {
                try {
                    insertedIds.addAll(process(stored, sensor, dataSourceId.get()));
                } catch (GiosDataFormatException e) {
                    failed++;
                    log.warn("GIOŚ data/getData sensor {}: unexpected response format: {}",
                            sensor.externalId(), e.getMessage());
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("GIOŚ data/getData sensor {}: measurements could not be saved", sensor.externalId(), e);
                }
            } else if (isManualSensor(stored)) {
                manualSkipped++;
                log.debug("GIOŚ data/getData sensor {} is a manual sensor, no live data", sensor.externalId());
            } else {
                failed++;
                log.warn("GIOŚ data/getData sensor {}: {}", sensor.externalId(), stored.describeFailure());
            }
        }

        return summarize(new LiveImportResult(importRunId, sensors.size(), asked, insertedIds, manualSkipped, failed,
                abortReason, cancelled, Duration.between(startedAt, clock.instant())));
    }

    public List<Long> process(GiosRawResponseDocument stored, SensorToPoll sensor, int dataSourceId) {
        LiveData data = parser.parse(stored.bodyAsJson());
        return writer.save(sensor, data, dataSourceId);
    }

    private GiosRawResponseDocument saveAndReload(GiosRawResponse raw, String importRunId) {
        GiosRawResponseDocument saved = rawStore.save(raw, importRunId);
        return rawStore.findById(saved.id())
                .orElseThrow(() -> new IllegalStateException("Raw response " + saved.id() + " not found after saving"));
    }

    private boolean isManualSensor(GiosRawResponseDocument stored) {
        String body = stored.bodyAsJson();
        if (stored.httpStatus() != 400 || body == null) {
            return false;
        }
        try {
            GiosErrorResponse error = jsonMapper.readValue(body, GiosErrorResponse.class);
            return MANUAL_SENSOR_ERROR.equals(error.errorCode());
        } catch (JacksonException e) {
            return false;
        }
    }

    private LiveImportResult summarize(LiveImportResult result) {
        String outcome = result.aborted() ? "aborted (" + result.abortReason() + ")"
                : result.cancelled() ? "cancelled" : "finished";
        log.info("GIOŚ live import {} {}: {} sensors, {} asked, {} rows inserted, {} manual skipped, {} failed, in {} s",
                result.importRunId(), outcome, result.sensors(), result.asked(), result.insertedIds().size(),
                result.manualSkipped(), result.failed(), result.duration().toSeconds());
        return result;
    }
}
