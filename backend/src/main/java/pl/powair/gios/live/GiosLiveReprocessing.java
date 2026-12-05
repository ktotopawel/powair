package pl.powair.gios.live;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import pl.powair.gios.client.GiosClient;
import pl.powair.gios.raw.GiosRawResponseDocument;
import pl.powair.gios.raw.GiosRawResponseStore;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class GiosLiveReprocessing {

    static final int PROGRESS_EVERY = 10_000;

    private final GiosRawResponseStore rawStore;
    private final GiosMeasurementWriter writer;
    private final GiosLiveImport liveImport;
    private final Clock clock;

    public ReprocessResult run() {
        String runId = UUID.randomUUID().toString();
        Instant startedAt = clock.instant();

        Optional<Integer> dataSourceId = writer.findLiveSourceId();
        if (dataSourceId.isEmpty()) {
            log.error("GIOŚ reprocessing {} aborted: no data source of type live_api in the database", runId);
            return summarize(new ReprocessResult(runId, 0, 0, 0, 0, true, false,
                    Duration.between(startedAt, clock.instant())));
        }

        Map<Integer, SensorToPoll> sensors = writer.findAllSensorsByExternalId();
        log.info("GIOŚ reprocessing {} started: stored {} responses, {} sensors known",
                runId, GiosClient.CURRENT_DATA_ENDPOINT, sensors.size());

        int documents = 0;
        int rowsInserted = 0;
        int unknownSensor = 0;
        int failed = 0;
        boolean cancelled = false;

        try (Stream<GiosRawResponseDocument> stored = rawStore.streamSuccessfulOldestFirst(GiosClient.CURRENT_DATA_ENDPOINT)) {
            Iterator<GiosRawResponseDocument> iterator = stored.iterator();
            while (iterator.hasNext()) {
                if (Thread.currentThread().isInterrupted()) {
                    cancelled = true;
                    break;
                }
                GiosRawResponseDocument document = iterator.next();
                documents++;

                SensorToPoll sensor = sensorOf(document, sensors);
                if (sensor == null) {
                    unknownSensor++;
                } else {
                    try {
                        rowsInserted += liveImport.process(document, sensor, dataSourceId.get()).size();
                    } catch (GiosDataFormatException e) {
                        failed++;
                        log.warn("GIOŚ reprocessing {}: document {} of sensor {} has an unexpected format: {}",
                                runId, document.id(), sensor.externalId(), e.getMessage());
                    } catch (RuntimeException e) {
                        failed++;
                        log.warn("GIOŚ reprocessing {}: document {} of sensor {} could not be saved",
                                runId, document.id(), sensor.externalId(), e);
                    }
                }

                if (documents % PROGRESS_EVERY == 0) {
                    log.info("GIOŚ reprocessing {}: {} documents processed, {} rows inserted so far",
                            runId, documents, rowsInserted);
                }
            }
        }

        return summarize(new ReprocessResult(runId, documents, rowsInserted, unknownSensor, failed, false, cancelled,
                Duration.between(startedAt, clock.instant())));
    }

    private static SensorToPoll sensorOf(GiosRawResponseDocument document, Map<Integer, SensorToPoll> sensors) {
        if (document.params() == null || !(document.params().get("sensorId") instanceof Number sensorId)) {
            return null;
        }
        return sensors.get(sensorId.intValue());
    }

    private ReprocessResult summarize(ReprocessResult result) {
        String outcome = result.aborted() ? "aborted" : result.cancelled() ? "cancelled" : "finished";
        log.info("GIOŚ reprocessing {} {}: {} documents, {} rows inserted, {} of unknown sensors, {} failed, in {} s",
                result.reprocessRunId(), outcome, result.documents(), result.rowsInserted(), result.unknownSensor(),
                result.failed(), result.duration().toSeconds());
        return result;
    }
}
