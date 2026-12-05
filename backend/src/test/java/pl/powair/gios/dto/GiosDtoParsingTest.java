package pl.powair.gios.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GiosDtoParsingTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void parsesStationList() throws IOException {
        GiosStationListResponse response = read("station-findAll.json", GiosStationListResponse.class);

        assertThat(response.totalPages()).isEqualTo(1);
        assertThat(response.stations()).hasSize(287);
        assertThat(response.stations()).extracting(GiosStation::id).doesNotHaveDuplicates();
        assertThat(response.stations()).allSatisfy(station -> {
            assertThat(station.id()).isPositive();
            assertThat(station.code()).isNotBlank();
            assertThat(station.name()).isNotBlank();
            assertThat(station.latitude()).isNotNull();
            assertThat(station.longitude()).isNotNull();
        });
    }

    @Test
    void parsesKatowiceKossuthaStation() throws IOException {
        GiosStation station = read("station-findAll.json", GiosStationListResponse.class).stations().stream()
                .filter(s -> s.id() == 814)
                .findFirst()
                .orElseThrow();

        assertThat(station.code()).isEqualTo("SlKatoKossut");
        assertThat(station.name()).isEqualTo("Katowice, ul. Kossutha");
        assertThat(station.city()).isEqualTo("Katowice");
        assertThat(station.voivodeship()).isEqualTo("ŚLĄSKIE");
        assertThat(station.street()).isEqualTo("ul. Kossutha 6");
        assertThat(station.latitude()).isEqualByComparingTo("50.264611");
        assertThat(station.longitude()).isEqualByComparingTo("18.975028");
    }

    @Test
    void keepsMissingStreetAsNull() throws IOException {
        List<GiosStation> stations = read("station-findAll.json", GiosStationListResponse.class).stations();

        assertThat(stations).filteredOn(s -> s.street() == null).hasSize(8);
    }

    @Test
    void parsesSensorList() throws IOException {
        GiosSensorListResponse response = read("station-sensors-814.json", GiosSensorListResponse.class);

        assertThat(response.totalPages()).isEqualTo(1);
        assertThat(response.sensors()).hasSize(20);
        assertThat(response.sensors()).extracting(GiosSensor::id).doesNotHaveDuplicates();
        assertThat(response.sensors()).allSatisfy(sensor -> assertThat(sensor.stationId()).isEqualTo(814));
        assertThat(response.sensors().getFirst())
                .isEqualTo(new GiosSensor(5357, 814, "arsen w PM10", 60, "As(PM10)"));
    }

    @Test
    void parsesBothPm10SensorsOfOneStation() throws IOException {
        List<GiosSensor> sensors = read("station-sensors-814.json", GiosSensorListResponse.class).sensors();

        assertThat(sensors)
                .filteredOn(s -> s.pollutantCode().equals("PM10"))
                .extracting(GiosSensor::id)
                .containsExactly(5376, 5377);
    }

    @Test
    void rejectsNullStationId() {
        String json = """
                {"Lista stacji pomiarowych": [{"Identyfikator stacji": null, "Kod stacji": "X"}], "totalPages": 1}
                """;

        assertThatThrownBy(() -> mapper.readValue(json, GiosStationListResponse.class))
                .isInstanceOf(DatabindException.class);
    }

    @Test
    void rejectsMissingStationId() {
        String json = """
                {"Lista stacji pomiarowych": [{"Kod stacji": "X"}], "totalPages": 1}
                """;

        assertThatThrownBy(() -> mapper.readValue(json, GiosStationListResponse.class))
                .isInstanceOf(DatabindException.class);
    }

    @Test
    void rejectsNonNumericCoordinates() {
        String json = """
                {"Lista stacji pomiarowych": [{"Identyfikator stacji": 1, "WGS84 φ N": "abc"}], "totalPages": 1}
                """;

        assertThatThrownBy(() -> mapper.readValue(json, GiosStationListResponse.class))
                .isInstanceOf(DatabindException.class);
    }

    @Test
    void parsesCurrentDataOfSensor() throws IOException {
        List<GiosMeasurement> measurements =
                read("data-getData-5376.json", GiosMeasurementListResponse.class).measurements();

        assertThat(measurements).hasSize(63);
        assertThat(measurements.getFirst())
                .isEqualTo(new GiosMeasurement("SlKatoKossut-PM10-1g", "2026-10-25 14:00:00", new BigDecimal("6.7")));
    }

    @Test
    void keepsNullValueAsNull() throws IOException {
        List<GiosMeasurement> measurements =
                read("data-getData-handmade-null.json", GiosMeasurementListResponse.class).measurements();

        assertThat(measurements).extracting(GiosMeasurement::value)
                .containsExactly(new BigDecimal("8.1"), null, new BigDecimal("7.4"));
    }

    private <T> T read(String file, Class<T> type) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/gios/" + file)) {
            assertThat(in).as("test resource /gios/%s", file).isNotNull();
            return mapper.readValue(in, type);
        }
    }
}
