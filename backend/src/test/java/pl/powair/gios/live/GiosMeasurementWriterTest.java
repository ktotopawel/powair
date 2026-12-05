package pl.powair.gios.live;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(GiosMeasurementWriter.class)
class GiosMeasurementWriterTest {

    private static final Instant T1 = Instant.parse("2026-11-20T11:00:00Z");
    private static final Instant T2 = Instant.parse("2026-11-20T12:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18.6-alpine"));

    @Autowired
    private GiosMeasurementWriter writer;

    @Autowired
    private JdbcClient jdbc;

    private int liveSourceId;
    private int pollutantId;
    private int katowice;

    @BeforeEach
    void setUp() {
        liveSourceId = writer.findLiveSourceId().orElseThrow();
        pollutantId = jdbc.sql("INSERT INTO pollutants (code, name) VALUES ('PM10', 'pył zawieszony PM10') RETURNING id")
                .query(Integer.class).single();
        katowice = station(814, "SlKatoKossut", "ŚLĄSKIE", true);
    }

    @Test
    void findsSeededLiveSource() {
        Integer expected = jdbc.sql("SELECT id FROM data_sources WHERE name = 'GIOŚ API v1'").query(Integer.class).single();

        assertThat(writer.findLiveSourceId()).contains(expected);
    }

    @Test
    void listsOnlySensorsWithGiosIdOfActiveStations() {
        int inactive = station(900, "SlOld", "ŚLĄSKIE", false);
        sensor(katowice, 5376, null);
        sensor(katowice, null, null);
        sensor(inactive, 9001, null);

        List<SensorToPoll> sensors = writer.findSensorsToPoll(null);

        assertThat(sensors).extracting(SensorToPoll::externalId).containsExactly(5376);
    }

    @Test
    void filtersByVoivodeshipIgnoringCase() {
        int warsaw = station(530, "MzWarNiepodl", "MAZOWIECKIE", true);
        sensor(katowice, 5376, null);
        sensor(warsaw, 3584, null);

        assertThat(writer.findSensorsToPoll("śląskie")).extracting(SensorToPoll::externalId).containsExactly(5376);
        assertThat(writer.findSensorsToPoll(null)).hasSize(2);
    }

    @Test
    void reportsLatestMeasurementOrNull() {
        SensorToPoll withData = sensor(katowice, 5376, null);
        sensor(katowice, 5377, null);
        writer.save(withData, data("SlKatoKossut-PM10-1g", row(T1, "6.6"), row(T2, "6.7")), liveSourceId);

        List<SensorToPoll> sensors = writer.findSensorsToPoll(null);

        assertThat(sensors).extracting(SensorToPoll::latestMeasuredAt).containsExactly(T2, null);
    }

    @Test
    void insertsRowsAndReturnsTheirIds() {
        SensorToPoll sensor = sensor(katowice, 5376, null);

        List<Long> ids = writer.save(sensor, data("SlKatoKossut-PM10-1g", row(T2, "6.7"), row(T1, "6.6")), liveSourceId);

        assertThat(ids).hasSize(2);
        Map<String, Object> stored = jdbc.sql("SELECT * FROM measurements WHERE measured_at = :at")
                .param("at", OffsetDateTime.parse("2026-11-20T12:00:00Z")).query().singleRow();
        assertThat(stored).containsEntry("sensor_id", sensor.id()).containsEntry("data_source_id", liveSourceId);
        assertThat((BigDecimal) stored.get("value")).isEqualByComparingTo("6.7");
    }

    @Test
    void secondSaveOfSameRowsInsertsNothing() {
        SensorToPoll sensor = sensor(katowice, 5376, null);
        LiveData data = data("SlKatoKossut-PM10-1g", row(T2, "6.7"), row(T1, "6.6"));
        writer.save(sensor, data, liveSourceId);

        List<Long> ids = writer.save(sensor, data, liveSourceId);

        assertThat(ids).isEmpty();
        assertThat(countMeasurements()).isEqualTo(2);
    }

    @Test
    void returnsOnlyIdsOfNewRows() {
        SensorToPoll sensor = sensor(katowice, 5376, null);
        writer.save(sensor, data("SlKatoKossut-PM10-1g", row(T1, "6.6")), liveSourceId);

        List<Long> ids = writer.save(sensor, data("SlKatoKossut-PM10-1g", row(T2, "6.7"), row(T1, "6.6")), liveSourceId);

        assertThat(ids).hasSize(1);
        assertThat(jdbc.sql("SELECT measured_at FROM measurements WHERE id = :id").param("id", ids.getFirst())
                .query(OffsetDateTime.class).single().toInstant()).isEqualTo(T2);
    }

    @Test
    void assignsCodeAndAveraging() {
        SensorToPoll sensor = sensor(katowice, 5376, null);

        writer.save(sensor, data("SlKatoKossut-PM10-1g", row(T1, "6.6")), liveSourceId);

        assertThat(sensorRow(sensor.id())).containsEntry("code", "SlKatoKossut-PM10-1g").containsEntry("averaging", "1g");
    }

    @Test
    void assignsCodeWithoutAveragingForUnknownSuffix() {
        SensorToPoll sensor = sensor(katowice, 5376, null);

        writer.save(sensor, data("SlKatoKossut-PM10-8g", row(T1, "6.6")), liveSourceId);

        assertThat(sensorRow(sensor.id())).containsEntry("code", "SlKatoKossut-PM10-8g").containsEntry("averaging", null);
    }

    @Test
    void keepsExistingDifferentCode() {
        SensorToPoll sensor = sensor(katowice, 5376, "SlKatoKossut-PM10-24g");

        writer.save(sensor, data("SlKatoKossut-PM10-1g", row(T1, "6.6")), liveSourceId);

        assertThat(sensorRow(sensor.id())).containsEntry("code", "SlKatoKossut-PM10-24g");
    }

    @Test
    void savesMeasurementsWhenCodeBelongsToAnotherSensor() {
        sensor(katowice, 5376, "SlKatoKossut-PM10-1g");
        SensorToPoll other = sensor(katowice, 5377, null);

        List<Long> ids = writer.save(other, data("SlKatoKossut-PM10-1g", row(T1, "6.6")), liveSourceId);

        assertThat(ids).hasSize(1);
        assertThat(sensorRow(other.id())).containsEntry("code", null);
    }

    @Test
    void savesNothingForEmptyData() {
        SensorToPoll sensor = sensor(katowice, 5376, null);

        assertThat(writer.save(sensor, new LiveData(null, List.of()), liveSourceId)).isEmpty();
        assertThat(sensorRow(sensor.id())).containsEntry("code", null);
    }

    private int station(int externalId, String code, String voivodeship, boolean active) {
        return jdbc.sql("""
                        INSERT INTO stations (external_id, code, name, voivodeship, is_active)
                        VALUES (:externalId, :code, :code, :voivodeship, :active) RETURNING id
                        """)
                .param("externalId", externalId)
                .param("code", code)
                .param("voivodeship", voivodeship)
                .param("active", active)
                .query(Integer.class).single();
    }

    private SensorToPoll sensor(int stationId, Integer externalId, String code) {
        int id = jdbc.sql("""
                        INSERT INTO sensors (station_id, pollutant_id, external_id, code)
                        VALUES (:stationId, :pollutantId, :externalId, :code) RETURNING id
                        """)
                .param("stationId", stationId)
                .param("pollutantId", pollutantId)
                .param("externalId", externalId)
                .param("code", code)
                .query(Integer.class).single();
        return new SensorToPoll(id, externalId == null ? 0 : externalId, code, null);
    }

    private Map<String, Object> sensorRow(int id) {
        return jdbc.sql("SELECT code, averaging::text AS averaging FROM sensors WHERE id = :id")
                .param("id", id).query().singleRow();
    }

    private long countMeasurements() {
        return jdbc.sql("SELECT count(*) FROM measurements").query(Long.class).single();
    }

    private static LiveData data(String code, LiveRow... rows) {
        return new LiveData(code, List.of(rows));
    }

    private static LiveRow row(Instant at, String value) {
        return new LiveRow(at, new BigDecimal(value));
    }
}
