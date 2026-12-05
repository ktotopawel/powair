package pl.powair.gios.sync;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import pl.powair.gios.dto.GiosSensor;
import pl.powair.gios.dto.GiosSensorListResponse;
import pl.powair.gios.dto.GiosStation;
import pl.powair.gios.dto.GiosStationListResponse;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(GiosMetadataWriter.class)
class GiosMetadataWriterTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18.6-alpine"));

    @Autowired
    private GiosMetadataWriter writer;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void insertsAllStationsFromGios() throws IOException {
        upsertStations(sampleStations());

        assertThat(countStations()).isEqualTo(287);
    }

    @Test
    void storesStationFieldsAsGiven() throws IOException {
        upsertStations(sampleStations());

        Map<String, Object> row = stationRow(814);
        assertThat(row).containsEntry("code", "SlKatoKossut")
                .containsEntry("name", "Katowice, ul. Kossutha")
                .containsEntry("city", "Katowice")
                .containsEntry("voivodeship", "ŚLĄSKIE")
                .containsEntry("street", "ul. Kossutha 6")
                .containsEntry("is_active", true);
        assertThat((BigDecimal) row.get("latitude")).isEqualByComparingTo("50.264611");
        assertThat((BigDecimal) row.get("longitude")).isEqualByComparingTo("18.975028");
    }

    @Test
    void runningTwiceCreatesNoDuplicates() throws IOException {
        List<GiosStation> stations = sampleStations();
        upsertStations(stations);
        Integer firstId = internalId(814);

        upsertStations(stations);

        assertThat(countStations()).isEqualTo(287);
        assertThat(internalId(814)).isEqualTo(firstId);
    }

    @Test
    void updatesChangedFieldsAndKeepsInternalId() {
        upsertStations(List.of(station(814, "Old name", "ul. Stara 1")));
        Integer id = internalId(814);

        upsertStations(List.of(station(814, "New name", null)));

        Map<String, Object> row = stationRow(814);
        assertThat(row.get("id")).isEqualTo(id);
        assertThat(row).containsEntry("name", "New name");
        assertThat(row.get("street")).isNull();
    }

    @Test
    void reactivatesStationThatReturnedToGios() {
        upsertStations(List.of(station(814, "Katowice", "ul. Kossutha 6")));
        jdbc.sql("UPDATE stations SET is_active = false WHERE external_id = 814").update();

        upsertStations(List.of(station(814, "Katowice", "ul. Kossutha 6")));

        assertThat(stationRow(814)).containsEntry("is_active", true);
    }

    @Test
    void stationWithCodeOfAnotherStationFails() {
        writer.upsertStation(station(814, "Katowice", "ul. Kossutha 6"));

        assertThatThrownBy(() -> writer.upsertStation(station(999999, "Katowice (new)", "ul. Kossutha 6")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"91", "-90.5", "1000"})
    void stationWithLatitudeOutsideTheAllowedRangeFails(String latitude) {
        GiosStation station = new GiosStation(814, "SlKatoKossut", "Katowice", new BigDecimal(latitude),
                new BigDecimal("18.975028"), "Katowice", "ŚLĄSKIE", null);

        assertThatThrownBy(() -> writer.upsertStation(station))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void stationWithoutNameFails() {
        assertThatThrownBy(() -> writer.upsertStation(station(814, null, "ul. Kossutha 6")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void insertsEachPollutantOnceWithItsUnit() throws IOException {
        writer.upsertPollutants(sampleSensors());

        assertThat(count("pollutants")).isEqualTo(18);
        assertThat(pollutantRow("PM10")).containsEntry("name", "pył zawieszony PM10")
                .containsEntry("unit", "µg/m3");
        assertThat(pollutantRow("BaP(PM10)")).containsEntry("unit", "ng/m3");
        assertThat(pollutantRow("Pb(PM10)")).containsEntry("unit", "µg/m3");
    }

    @Test
    void runningPollutantsTwiceCreatesNoDuplicatesAndUpdatesName() throws IOException {
        writer.upsertPollutants(sampleSensors());
        Integer id = pollutantId("PM10");

        writer.upsertPollutants(List.of(new GiosSensor(5376, 814, "PM10 renamed", 3, "PM10")));

        assertThat(count("pollutants")).isEqualTo(18);
        assertThat(pollutantRow("PM10")).containsEntry("id", id)
                .containsEntry("name", "PM10 renamed");
    }

    @Test
    void insertsSensorsLinkedToInternalStationAndPollutantIds() throws IOException {
        writeStationsAndPollutants();

        writer.upsertSensors(sampleSensors());

        assertThat(count("sensors")).isEqualTo(20);
        Map<String, Object> row = sensorRow(5376);
        assertThat(row).containsEntry("station_id", internalId(814))
                .containsEntry("pollutant_id", pollutantId("PM10"));
        assertThat(row.get("code")).isNull();
        assertThat(row.get("averaging")).isNull();
    }

    @Test
    void runningSensorsTwiceCreatesNoDuplicates() throws IOException {
        writeStationsAndPollutants();
        writer.upsertSensors(sampleSensors());
        Object id = sensorRow(5376).get("id");

        writer.upsertSensors(sampleSensors());

        assertThat(count("sensors")).isEqualTo(20);
        assertThat(sensorRow(5376)).containsEntry("id", id);
    }

    @Test
    void sensorOfUnknownStationFails() throws IOException {
        writeStationsAndPollutants();
        List<GiosSensor> unknownStation = List.of(new GiosSensor(999999, 123456789, "pył zawieszony PM10", 3, "PM10"));

        assertThatThrownBy(() -> writer.upsertSensors(unknownStation))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deactivatesOnlyStationsMissingFromGios() throws IOException {
        List<GiosStation> stations = sampleStations();
        upsertStations(stations);

        int deactivated = writer.deactivateStationsMissingFrom(externalIdsWithout(stations, 814));

        assertThat(deactivated).isEqualTo(1);
        assertThat(stationRow(814)).containsEntry("is_active", false);
        assertThat(countActiveStations()).isEqualTo(286);
    }

    @Test
    void doesNotCountStationsThatAreAlreadyInactive() throws IOException {
        List<GiosStation> stations = sampleStations();
        upsertStations(stations);
        writer.deactivateStationsMissingFrom(externalIdsWithout(stations, 814));

        int deactivated = writer.deactivateStationsMissingFrom(externalIdsWithout(stations, 814));

        assertThat(deactivated).isZero();
    }

    @Test
    void deactivationKeepsStationAndItsSensors() throws IOException {
        writeStationsAndPollutants();
        writer.upsertSensors(sampleSensors());

        writer.deactivateStationsMissingFrom(externalIdsWithout(sampleStations(), 814));

        assertThat(countStations()).isEqualTo(287);
        assertThat(count("sensors")).isEqualTo(20);
    }

    @Test
    void refusesToDeactivateWhenGiosListIsEmpty() throws IOException {
        upsertStations(sampleStations());

        assertThatIllegalArgumentException().isThrownBy(() -> writer.deactivateStationsMissingFrom(List.of()));
        assertThat(countActiveStations()).isEqualTo(287);
    }

    private void writeStationsAndPollutants() throws IOException {
        upsertStations(sampleStations());
        writer.upsertPollutants(sampleSensors());
    }

    private List<Integer> externalIdsWithout(List<GiosStation> stations, int externalId) {
        return stations.stream()
                .map(GiosStation::id)
                .filter(id -> id != externalId)
                .toList();
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private int countActiveStations() {
        return jdbc.sql("SELECT count(*) FROM stations WHERE is_active").query(Integer.class).single();
    }

    private Integer pollutantId(String code) {
        return jdbc.sql("SELECT id FROM pollutants WHERE code = :code")
                .param("code", code)
                .query(Integer.class)
                .single();
    }

    private Map<String, Object> pollutantRow(String code) {
        return jdbc.sql("SELECT * FROM pollutants WHERE code = :code")
                .param("code", code)
                .query()
                .singleRow();
    }

    private Map<String, Object> sensorRow(int externalId) {
        return jdbc.sql("SELECT * FROM sensors WHERE external_id = :externalId")
                .param("externalId", externalId)
                .query()
                .singleRow();
    }

    private List<GiosSensor> sampleSensors() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/gios/station-sensors-814.json")) {
            assertThat(in).isNotNull();
            return JsonMapper.builder().build().readValue(in, GiosSensorListResponse.class).sensors();
        }
    }

    private void upsertStations(List<GiosStation> stations) {
        stations.forEach(writer::upsertStation);
    }

    private GiosStation station(int externalId, String name, String street) {
        return new GiosStation(externalId, "SlKatoKossut", name, new BigDecimal("50.264611"),
                new BigDecimal("18.975028"), "Katowice", "ŚLĄSKIE", street);
    }

    private int countStations() {
        return count("stations");
    }

    private Integer internalId(int externalId) {
        return jdbc.sql("SELECT id FROM stations WHERE external_id = :externalId")
                .param("externalId", externalId)
                .query(Integer.class)
                .single();
    }

    private Map<String, Object> stationRow(int externalId) {
        return jdbc.sql("SELECT * FROM stations WHERE external_id = :externalId")
                .param("externalId", externalId)
                .query()
                .singleRow();
    }

    private List<GiosStation> sampleStations() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/gios/station-findAll.json")) {
            assertThat(in).isNotNull();
            return JsonMapper.builder().build().readValue(in, GiosStationListResponse.class).stations();
        }
    }
}
