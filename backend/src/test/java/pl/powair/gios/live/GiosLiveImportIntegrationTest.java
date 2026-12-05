package pl.powair.gios.live;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import pl.powair.TestcontainersConfiguration;
import pl.powair.gios.client.GiosClient;
import pl.powair.gios.client.GiosRawResponse;
import pl.powair.gios.live.LiveImportResult.AbortReason;
import pl.powair.gios.raw.GiosRawResponseDocument;
import pl.powair.gios.raw.GiosRawResponseRepository;
import pl.powair.gios.raw.GiosRawResponseStore;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class GiosLiveImportIntegrationTest {

    private static final int AUTOMATIC = 5376;
    private static final int MANUAL = 5377;
    private static final int BROKEN = 5378;

    @MockitoBean
    private GiosClient client;

    @MockitoSpyBean
    private GiosRawResponseStore rawStore;

    @Autowired
    private GiosLiveImport liveImport;

    @Autowired
    private GiosLiveReprocessing reprocessing;

    @Autowired
    private GiosRawResponseRepository rawRepository;

    @Autowired
    private JdbcClient jdbc;

    private final Map<Integer, Reply> replies = new HashMap<>();
    private int stationId;
    private int pollutantId;

    @BeforeEach
    void setUp() throws IOException {
        jdbc.sql("TRUNCATE measurements, sensors, stations, pollutants CASCADE").update();
        rawRepository.deleteAll();

        stationId = jdbc.sql("""
                        INSERT INTO stations (external_id, code, name, voivodeship, is_active)
                        VALUES (814, 'SlKatoKossut', 'Katowice, ul. Kossutha', 'ŚLĄSKIE', true) RETURNING id
                        """)
                .query(Integer.class).single();
        pollutantId = jdbc.sql("INSERT INTO pollutants (code, name) VALUES ('PM10', 'pył zawieszony PM10') RETURNING id")
                .query(Integer.class).single();

        replies.put(AUTOMATIC, new Reply(200, resource("data-getData-5376.json")));
        replies.put(MANUAL, new Reply(400, resource("data-getData-5377-manual-error.json")));
        replies.put(BROKEN, new Reply(500, "upstream down"));

        when(client.fetchCurrentData(anyInt(), anyInt())).thenAnswer(invocation -> {
            int sensorId = invocation.getArgument(0);
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("sensorId", sensorId);
            params.put("size", invocation.getArgument(1));
            Reply reply = replies.get(sensorId);
            if (reply == null) {
                return GiosRawResponse.noResponse(GiosClient.CURRENT_DATA_ENDPOINT, params, "Connection refused", Instant.now());
            }
            return new GiosRawResponse(GiosClient.CURRENT_DATA_ENDPOINT, params, reply.status(), reply.body(), Instant.now());
        });
    }

    @Test
    void fillsMeasurementsFromLiveSource() {
        sensors(AUTOMATIC, MANUAL);

        LiveImportResult result = liveImport.run();

        assertThat(result.aborted()).isFalse();
        assertThat(result.asked()).isEqualTo(2);
        assertThat(result.insertedIds()).hasSize(63);
        assertThat(result.manualSkipped()).isEqualTo(1);
        assertThat(result.failed()).isZero();
        assertThat(count("measurements")).isEqualTo(63);
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM measurements m JOIN data_sources d ON d.id = m.data_source_id
                        WHERE d.source_type = 'live_api'
                        """).query(Long.class).single()).isEqualTo(63);
        assertThat(jdbc.sql("SELECT max(measured_at) FROM measurements").query(OffsetDateTime.class).single().toInstant())
                .isEqualTo(Instant.parse("2026-10-25T13:00:00Z"));
        assertThat(jdbc.sql("SELECT code FROM sensors WHERE external_id = :id").param("id", AUTOMATIC)
                .query(String.class).single()).isEqualTo("SlKatoKossut-PM10-1g");
    }

    @Test
    void secondRunInsertsNothing() {
        sensors(AUTOMATIC, MANUAL);
        liveImport.run();

        LiveImportResult second = liveImport.run();

        assertThat(second.insertedIds()).isEmpty();
        assertThat(count("measurements")).isEqualTo(63);
    }

    @Test
    void manualAndBrokenSensorsAreRecordedAndOthersImported() {
        sensors(AUTOMATIC, MANUAL, BROKEN);

        LiveImportResult result = liveImport.run();

        assertThat(result.aborted()).isFalse();
        assertThat(result.manualSkipped()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(count("measurements")).isEqualTo(63);
        List<GiosRawResponseDocument> documents = rawRepository.findAll();
        assertThat(documents).hasSize(3);
        assertThat(documents).extracting(GiosRawResponseDocument::httpStatus).containsExactlyInAnyOrder(200, 400, 500);
        assertThat(documents).allSatisfy(document -> {
            assertThat(document.importRunId()).isEqualTo(result.importRunId());
            assertThat(document.params()).containsKey("sensorId");
        });
    }

    @Test
    void abortsAfterTenConsecutiveFailures() {
        sensors(9001, 9002, 9003, 9004, 9005, 9006, 9007, 9008, 9009, 9010, 9011, 9012);

        LiveImportResult result = liveImport.run();

        assertThat(result.abortReason()).isEqualTo(AbortReason.GIOS_UNAVAILABLE);
        assertThat(result.asked()).isEqualTo(10);
        assertThat(result.failed()).isEqualTo(10);
        verify(client, times(10)).fetchCurrentData(anyInt(), anyInt());
        assertThat(rawRepository.count()).isEqualTo(10);
    }

    @Test
    void anyResponseBelow500ResetsTheFailureCounter() {
        sensors(9001, 9002, 9003, 9004, 9005, 9006, 9007, 9008, 9009, MANUAL,
                9011, 9012, 9013, 9014, 9015, 9016, 9017, 9018, 9019);

        LiveImportResult result = liveImport.run();

        assertThat(result.aborted()).isFalse();
        assertThat(result.asked()).isEqualTo(19);
        assertThat(result.failed()).isEqualTo(18);
        assertThat(result.manualSkipped()).isEqualTo(1);
    }

    @Test
    void mongoFailureAbortsTheRunBeforeAnythingReachesPostgres() {
        sensors(AUTOMATIC, MANUAL);
        doThrow(new DataAccessResourceFailureException("MongoDB down")).when(rawStore).save(any(), anyString());

        LiveImportResult result = liveImport.run();

        assertThat(result.abortReason()).isEqualTo(AbortReason.RAW_STORE_FAILED);
        assertThat(result.asked()).isEqualTo(1);
        assertThat(count("measurements")).isZero();
    }

    @Test
    void reprocessingRebuildsMeasurementsWithoutCallingGios() {
        sensors(AUTOMATIC, MANUAL);
        liveImport.run();
        jdbc.sql("TRUNCATE measurements CASCADE").update();
        clearInvocations(client);

        ReprocessResult result = reprocessing.run();

        assertThat(result.documents()).isEqualTo(1);
        assertThat(result.rowsInserted()).isEqualTo(63);
        assertThat(result.failed()).isZero();
        assertThat(count("measurements")).isEqualTo(63);
        verifyNoInteractions(client);
    }

    @Test
    void reprocessingTwiceInsertsNothingTheSecondTime() {
        sensors(AUTOMATIC);
        liveImport.run();

        ReprocessResult result = reprocessing.run();

        assertThat(result.rowsInserted()).isZero();
        assertThat(count("measurements")).isEqualTo(63);
    }

    @Test
    void reprocessingSkipsResponsesOfUnknownSensors() {
        sensors(AUTOMATIC);
        liveImport.run();
        jdbc.sql("DELETE FROM sensors WHERE external_id = :id").param("id", AUTOMATIC).update();

        ReprocessResult result = reprocessing.run();

        assertThat(result.documents()).isEqualTo(1);
        assertThat(result.unknownSensor()).isEqualTo(1);
        assertThat(count("measurements")).isZero();
    }

    private void sensors(int... externalIds) {
        for (int externalId : externalIds) {
            jdbc.sql("""
                            INSERT INTO sensors (station_id, pollutant_id, external_id)
                            VALUES (:stationId, :pollutantId, :externalId)
                            """)
                    .param("stationId", stationId)
                    .param("pollutantId", pollutantId)
                    .param("externalId", externalId)
                    .update();
        }
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private String resource(String file) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/gios/" + file)) {
            assertThat(in).as("test resource /gios/%s", file).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private record Reply(int status, String body) {
    }
}
