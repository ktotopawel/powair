package pl.powair.measurement;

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
import pl.powair.measurement.dto.CurrentValue;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(CurrentValueRepository.class)
class CurrentValueRepositoryTest {

    private static final Instant H12 = Instant.parse("2026-12-05T12:00:00Z");
    private static final Instant H13 = Instant.parse("2026-12-05T13:00:00Z");
    private static final Instant H14 = Instant.parse("2026-12-05T14:00:00Z");

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18.6-alpine"));

    @Autowired
    private CurrentValueRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private int live;
    private int archive;
    private int pm10;
    private int pm25;
    private int no;
    private int bap;
    private int katowice;

    @BeforeEach
    void setUp() {
        live = jdbc.sql("SELECT id FROM data_sources WHERE source_type = 'live_api'").query(Integer.class).single();
        archive = jdbc.sql("SELECT id FROM data_sources WHERE source_type = 'archive'").query(Integer.class).single();
        pm10 = pollutant("PM10", "pył zawieszony PM10", "µg/m3");
        pm25 = pollutant("PM2.5", "pył zawieszony PM2.5", "µg/m3");
        no = pollutant("NO", "tlenek azotu", "µg/m3");
        bap = pollutant("BaP(PM10)", "benzo(a)piren w PM10", "ng/m3");
        katowice = station("Katowice, ul. Kossutha", true);
    }

    @Test
    void returnsOneEntryPerPollutantSortedByCode() {
        sensor(katowice, pm10, "1g");
        sensor(katowice, pm10, null);
        sensor(katowice, pm25, "1g");
        sensor(katowice, bap, null);
        sensor(katowice, no, "1g");

        assertThat(repository.findLatestPerPollutant(katowice))
                .extracting(CurrentValue::code)
                .containsExactly("BaP(PM10)", "NO", "PM10", "PM2.5");
    }

    @Test
    void returnsTheNewestValueWithItsMetadata() {
        int sensor = sensor(katowice, pm10, "1g");
        measurement(sensor, H12, "40.100", live);
        measurement(sensor, H14, "76.900", live);
        measurement(sensor, H13, "55.000", live);

        assertThat(repository.findLatestPerPollutant(katowice)).singleElement().satisfies(value -> {
            assertThat(value.code()).isEqualTo("PM10");
            assertThat(value.name()).isEqualTo("pył zawieszony PM10");
            assertThat(value.unit()).isEqualTo("µg/m3");
            assertThat(value.value()).isEqualByComparingTo("76.9");
            assertThat(value.measuredAt()).isEqualTo(H14);
            assertThat(value.averaging()).isEqualTo("1g");
            assertThat(value.source()).isEqualTo("live_api");
        });
    }

    @Test
    void newestValueWinsAcrossSensorsOfOnePollutant() {
        int hourly = sensor(katowice, pm10, "1g");
        int daily = sensor(katowice, pm10, "24g");
        measurement(hourly, H12, "40.000", live);
        measurement(daily, H13, "35.000", archive);

        assertThat(repository.findLatestPerPollutant(katowice)).singleElement().satisfies(value -> {
            assertThat(value.value()).isEqualByComparingTo("35");
            assertThat(value.averaging()).isEqualTo("24g");
            assertThat(value.source()).isEqualTo("archive");
        });
    }

    @Test
    void hourlySensorWinsATieWithADailySensor() {
        int daily = sensor(katowice, pm10, "24g");
        int hourly = sensor(katowice, pm10, "1g");
        measurement(daily, H14, "35.000", archive);
        measurement(hourly, H14, "76.900", live);

        assertThat(repository.findLatestPerPollutant(katowice)).singleElement().satisfies(value -> {
            assertThat(value.value()).isEqualByComparingTo("76.9");
            assertThat(value.averaging()).isEqualTo("1g");
        });
    }

    @Test
    void sensorWithDataWinsOverSensorWithoutData() {
        sensor(katowice, pm10, null);
        int hourly = sensor(katowice, pm10, "1g");
        measurement(hourly, H12, "40.000", live);

        assertThat(repository.findLatestPerPollutant(katowice)).singleElement()
                .satisfies(value -> assertThat(value.value()).isEqualByComparingTo("40"));
    }

    @Test
    void pollutantWithoutDataHasOnlyNulls() {
        sensor(katowice, bap, "24g");

        assertThat(repository.findLatestPerPollutant(katowice)).singleElement().satisfies(value -> {
            assertThat(value.code()).isEqualTo("BaP(PM10)");
            assertThat(value.unit()).isEqualTo("ng/m3");
            assertThat(value.value()).isNull();
            assertThat(value.measuredAt()).isNull();
            assertThat(value.averaging()).isNull();
            assertThat(value.source()).isNull();
        });
    }

    @Test
    void realZeroIsReturnedAsZero() {
        int sensor = sensor(katowice, no, "1g");
        measurement(sensor, H14, "0.000", live);

        assertThat(repository.findLatestPerPollutant(katowice)).singleElement().satisfies(value -> {
            assertThat(value.value()).isNotNull().isEqualByComparingTo("0");
            assertThat(value.measuredAt()).isEqualTo(H14);
        });
    }

    @Test
    void inactiveStationShowsItsLastValues() {
        int closed = station("Katowice, ul. Wrocławska", false);
        int sensor = sensor(closed, pm10, "1g");
        measurement(sensor, Instant.parse("2024-03-01T10:00:00Z"), "21.000", live);

        assertThat(repository.findLatestPerPollutant(closed)).singleElement()
                .satisfies(value -> assertThat(value.measuredAt()).isEqualTo(Instant.parse("2024-03-01T10:00:00Z")));
    }

    @Test
    void ignoresOtherStations() {
        int krakow = station("Kraków, al. Krasińskiego", true);
        int theirs = sensor(krakow, pm10, "1g");
        measurement(theirs, H14, "99.000", live);
        int ours = sensor(katowice, pm10, "1g");
        measurement(ours, H12, "40.000", live);

        assertThat(repository.findLatestPerPollutant(katowice)).singleElement()
                .satisfies(value -> assertThat(value.value()).isEqualByComparingTo("40"));
    }

    @Test
    void stationWithoutSensorsHasNoEntries() {
        assertThat(repository.findLatestPerPollutant(katowice)).isEmpty();
    }

    @Test
    void measuredAtIsTheStoredInstantRegardlessOfSessionTimeZone() {
        int sensor = sensor(katowice, pm10, "1g");
        measurement(sensor, H14, "76.900", live);
        jdbc.sql("SET TIME ZONE 'Europe/Warsaw'").update();

        List<CurrentValue> values = repository.findLatestPerPollutant(katowice);

        assertThat(values).singleElement().satisfies(value -> assertThat(value.measuredAt()).isEqualTo(H14));
    }

    private int pollutant(String code, String name, String unit) {
        return jdbc.sql("INSERT INTO pollutants (code, name, unit) VALUES (:code, :name, :unit) RETURNING id")
                .param("code", code)
                .param("name", name)
                .param("unit", unit)
                .query(Integer.class)
                .single();
    }

    private int station(String name, boolean active) {
        return jdbc.sql("INSERT INTO stations (name, is_active) VALUES (:name, :active) RETURNING id")
                .param("name", name)
                .param("active", active)
                .query(Integer.class)
                .single();
    }

    private int sensor(int stationId, int pollutantId, String averaging) {
        return jdbc.sql("""
                        INSERT INTO sensors (station_id, pollutant_id, averaging)
                        VALUES (:station, :pollutant, CAST(:averaging AS averaging_period))
                        RETURNING id
                        """)
                .param("station", stationId)
                .param("pollutant", pollutantId)
                .param("averaging", averaging)
                .query(Integer.class)
                .single();
    }

    private void measurement(int sensorId, Instant measuredAt, String value, int sourceId) {
        jdbc.sql("""
                        INSERT INTO measurements (sensor_id, data_source_id, measured_at, value)
                        VALUES (:sensor, :source, :measuredAt, CAST(:value AS numeric))
                        """)
                .param("sensor", sensorId)
                .param("source", sourceId)
                .param("measuredAt", OffsetDateTime.ofInstant(measuredAt, ZoneOffset.UTC))
                .param("value", value)
                .update();
    }
}
