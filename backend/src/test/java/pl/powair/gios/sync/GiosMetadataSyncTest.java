package pl.powair.gios.sync;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;
import pl.powair.TestcontainersConfiguration;
import pl.powair.gios.client.GiosClient;
import pl.powair.gios.client.GiosRawResponse;
import pl.powair.gios.dto.GiosStation;
import pl.powair.gios.dto.GiosStationListResponse;
import pl.powair.gios.raw.GiosRawResponseDocument;
import pl.powair.gios.raw.GiosRawResponseRepository;
import pl.powair.gios.raw.GiosRawResponseStore;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class GiosMetadataSyncTest {

    private static final int KATOWICE_KOSSUTHA = 814;
    private static final String EMPTY_SENSORS = "{\"Lista stanowisk pomiarowych dla podanej stacji\":[],\"totalPages\":1}";

    @MockitoBean
    private GiosClient client;

    @Autowired
    private GiosMetadataSync sync;

    @Autowired
    private GiosRawResponseStore rawStore;

    @Autowired
    private GiosMetadataWriter writer;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private GiosRawResponseRepository rawRepository;

    @Autowired
    private JdbcClient jdbc;

    private String stationsJson;
    private String sensors814Json;

    @BeforeEach
    void setUp() throws IOException {
        jdbc.sql("TRUNCATE sensors, stations, pollutants CASCADE").update();
        rawRepository.deleteAll();

        stationsJson = resource("/gios/station-findAll.json");
        sensors814Json = resource("/gios/station-sensors-814.json");

        when(client.fetchStations(0)).thenReturn(ok("station/findAll", Map.of("page", 0), stationsJson));
        when(client.fetchSensors(anyInt())).thenAnswer(invocation -> {
            int stationId = invocation.getArgument(0);
            String body = stationId == KATOWICE_KOSSUTHA ? sensors814Json : EMPTY_SENSORS;
            return ok("station/sensors", Map.of("stationId", stationId), body);
        });
    }

    @Test
    void fillsStationsPollutantsAndSensors() {
        SyncResult result = sync.run();

        assertThat(result.aborted()).isFalse();
        assertThat(result.cancelled()).isFalse();
        assertThat(result.stations()).isEqualTo(287);
        assertThat(result.skippedStations()).isZero();
        assertThat(result.sensorStationsOk()).isEqualTo(287);
        assertThat(result.sensorStationsFailed()).isZero();
        assertThat(count("stations")).isEqualTo(287);
        assertThat(count("pollutants")).isEqualTo(18);
        assertThat(count("sensors")).isEqualTo(20);
    }

    @Test
    void stationWhoseCodeIsTakenIsSkippedAndOthersContinue() {
        jdbc.sql("""
                INSERT INTO stations (external_id, code, name, is_active)
                VALUES (999999, 'SlKatoKossut', 'Katowice, old station', false)
                """).update();

        SyncResult result = sync.run();

        assertThat(result.aborted()).isFalse();
        assertThat(result.skippedStations()).isEqualTo(1);
        assertThat(result.sensorStationsOk()).isEqualTo(286);
        assertThat(result.sensorStationsFailed()).isZero();
        assertThat(count("stations")).isEqualTo(287);
        assertThat(jdbc.sql("SELECT count(*) FROM stations WHERE external_id = :id")
                .param("id", KATOWICE_KOSSUTHA)
                .query(Integer.class)
                .single()).isZero();
        assertThat(jdbc.sql("SELECT name FROM stations WHERE code = 'SlKatoKossut'")
                .query(String.class)
                .single()).isEqualTo("Katowice, old station");
        verify(client, never()).fetchSensors(KATOWICE_KOSSUTHA);
    }

    @Test
    void runningTwiceKeepsRowCounts() {
        sync.run();

        sync.run();

        assertThat(count("stations")).isEqualTo(287);
        assertThat(count("pollutants")).isEqualTo(18);
        assertThat(count("sensors")).isEqualTo(20);
    }

    @Test
    void savesEveryResponseToMongoWithTheRunId() {
        SyncResult result = sync.run();

        List<GiosRawResponseDocument> documents = rawRepository.findAll();
        assertThat(documents).hasSize(1 + 287);
        assertThat(documents).allSatisfy(document -> assertThat(document.importRunId()).isEqualTo(result.importRunId()));
    }

    @Test
    void serverErrorForOneStationIsRecordedAndOthersContinue() {
        int failingStation = firstStationOtherThan814();
        when(client.fetchSensors(failingStation))
                .thenReturn(response("station/sensors", Map.of("stationId", failingStation), 500, "Internal Server Error"));

        SyncResult result = sync.run();

        assertThat(result.sensorStationsFailed()).isEqualTo(1);
        assertThat(result.sensorStationsOk()).isEqualTo(286);
        assertThat(count("sensors")).isEqualTo(20);
        assertThat(rawRepository.findAll())
                .filteredOn(document -> document.httpStatus() == 500)
                .singleElement()
                .satisfies(document -> {
                    assertThat(document.endpoint()).isEqualTo("station/sensors");
                    assertThat(document.params()).containsEntry("stationId", failingStation);
                    assertThat(document.rawBody()).isEqualTo("Internal Server Error");
                });
    }

    @Test
    void timeoutForOneStationDoesNotStopTheRun() {
        int failingStation = firstStationOtherThan814();
        when(client.fetchSensors(failingStation)).thenThrow(new ResourceAccessException("Read timed out"));

        SyncResult result = sync.run();

        assertThat(result.sensorStationsFailed()).isEqualTo(1);
        assertThat(result.sensorStationsOk()).isEqualTo(286);
        assertThat(count("sensors")).isEqualTo(20);
    }

    @Test
    void interruptStopsTheRunInsteadOfFailingEveryStation() {
        int interruptedStation = firstStationOtherThan814();
        when(client.fetchSensors(interruptedStation)).thenAnswer(_ -> {
            Thread.currentThread().interrupt();
            throw new ResourceAccessException("Request was interrupted");
        });

        SyncResult result = sync.run();
        boolean interruptFlagKept = Thread.interrupted();

        assertThat(interruptFlagKept).isTrue();
        assertThat(result.cancelled()).isTrue();
        assertThat(result.sensorStationsFailed()).isEqualTo(1);
        assertThat(result.sensorStationsOk() + result.sensorStationsFailed()).isLessThan(287);
        verify(client, times(result.sensorStationsOk() + 1)).fetchSensors(anyInt());
    }

    @Test
    void failedStationListAbortsWithoutTouchingData() {
        sync.run();
        when(client.fetchStations(0)).thenReturn(response("station/findAll", Map.of("page", 0), 503, "Service Unavailable"));

        SyncResult result = sync.run();

        assertThat(result.aborted()).isTrue();
        assertThat(count("stations")).isEqualTo(287);
        assertThat(jdbc.sql("SELECT count(*) FROM stations WHERE is_active").query(Integer.class).single()).isEqualTo(287);
        assertThat(rawRepository.findAll())
                .filteredOn(document -> document.importRunId().equals(result.importRunId()))
                .singleElement()
                .satisfies(document -> assertThat(document.httpStatus()).isEqualTo(503));
        verify(client, times(287)).fetchSensors(anyInt());
    }

    @Test
    void invalidStationListJsonAbortsTheRun() {
        when(client.fetchStations(0)).thenReturn(ok("station/findAll", Map.of("page", 0), "<html>maintenance</html>"));

        SyncResult result = sync.run();

        assertThat(result.aborted()).isTrue();
        assertThat(count("stations")).isZero();
        verify(client, never()).fetchSensors(anyInt());
    }

    @Test
    void followsStationPagesUntilTotalPages() throws IOException {
        List<GiosStation> all = parseStations();
        when(client.fetchStations(0)).thenReturn(ok("station/findAll", Map.of("page", 0), stationPage(all.subList(0, 200), 2)));
        when(client.fetchStations(1)).thenReturn(ok("station/findAll", Map.of("page", 1), stationPage(all.subList(200, all.size()), 2)));

        SyncResult result = sync.run();

        assertThat(result.stations()).isEqualTo(287);
        assertThat(count("stations")).isEqualTo(287);
    }

    @Test
    void voivodeshipFilterLimitsOnlySensorRequests() {
        GiosMetadataSync slaskieOnly = new GiosMetadataSync(client, rawStore, writer, jsonMapper, new GiosSyncProperties(false, "śląskie"));
        long slaskieStations = parseStations().stream().filter(station -> "ŚLĄSKIE".equals(station.voivodeship())).count();

        SyncResult result = slaskieOnly.run();

        assertThat(count("stations")).isEqualTo(287);
        assertThat(result.sensorStationsOk()).isEqualTo((int) slaskieStations);
        verify(client, times((int) slaskieStations)).fetchSensors(anyInt());
        verify(client).fetchSensors(KATOWICE_KOSSUTHA);
    }

    private int firstStationOtherThan814() {
        return parseStations().stream()
                .map(GiosStation::id)
                .filter(id -> id != KATOWICE_KOSSUTHA)
                .findFirst()
                .orElseThrow();
    }

    private List<GiosStation> parseStations() {
        return jsonMapper.readValue(stationsJson, GiosStationListResponse.class).stations();
    }

    private String stationPage(List<GiosStation> stations, int totalPages) {
        String list = jsonMapper.writeValueAsString(jsonMapper.readTree(stationsJson).get("Lista stacji pomiarowych")
                .valueStream()
                .filter(node -> stations.stream().anyMatch(station -> station.id() == node.get("Identyfikator stacji").asInt()))
                .toList());
        return "{\"Lista stacji pomiarowych\":" + list + ",\"totalPages\":" + totalPages + "}";
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private GiosRawResponse ok(String endpoint, Map<String, Object> params, String body) {
        return response(endpoint, params, 200, body);
    }

    private GiosRawResponse response(String endpoint, Map<String, Object> params, int status, String body) {
        return new GiosRawResponse(endpoint, params, status, body, Instant.now());
    }

    private String resource(String path) throws IOException {
        try (InputStream in = getClass().getResourceAsStream(path)) {
            assertThat(in).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
