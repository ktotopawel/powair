package pl.powair.station;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import pl.powair.station.repository.PollutantRepository;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class PollutantRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18.6-alpine"));

    @Autowired
    private PollutantRepository repository;

    @Autowired
    private DataSource dataSource;

    private JdbcClient jdbc;

    private Integer katowice;
    private Integer krakow;
    private Integer withoutSensors;

    @BeforeEach
    void insertData() {
        jdbc = JdbcClient.create(dataSource);
        Integer pm10 = insertPollutant("PM10", "pył zawieszony PM10", "µg/m3");
        Integer pm25 = insertPollutant("PM2.5", "pył zawieszony PM2.5", "µg/m3");
        Integer no2 = insertPollutant("NO2", "dwutlenek azotu", "µg/m3");
        Integer co = insertPollutant("CO", "tlenek węgla", "mg/m3");
        Integer o3 = insertPollutant("O3", "ozon", "µg/m3");

        katowice = insertStation("Katowice, ul. Kossutha");
        krakow = insertStation("Kraków, al. Krasińskiego");
        withoutSensors = insertStation("Stacja bez czujników");

        insertSensor(katowice, pm10);
        insertSensor(katowice, pm10);
        insertSensor(katowice, pm25);
        insertSensor(katowice, no2);
        insertSensor(katowice, co);
        insertSensor(krakow, o3);
    }

    @Test
    void returnsDistinctPollutantsOfTheStationSortedByCode() {
        assertThat(repository.findMeasuredAtStation(katowice))
                .extracting(Pollutant::getCode)
                .containsExactly("CO", "NO2", "PM10", "PM2.5");
    }

    @Test
    void returnsNameAndUnit() {
        assertThat(repository.findMeasuredAtStation(katowice))
                .filteredOn(p -> p.getCode().equals("CO"))
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.getName()).isEqualTo("tlenek węgla");
                    assertThat(p.getUnit()).isEqualTo("mg/m3");
                });
    }

    @Test
    void doesNotReturnPollutantsOfOtherStations() {
        assertThat(repository.findMeasuredAtStation(krakow))
                .extracting(Pollutant::getCode)
                .containsExactly("O3");
    }

    @Test
    void stationWithoutSensorsHasNoPollutants() {
        assertThat(repository.findMeasuredAtStation(withoutSensors)).isEmpty();
    }

    @Test
    void unknownStationHasNoPollutants() {
        assertThat(repository.findMeasuredAtStation(-1)).isEmpty();
    }

    private Integer insertPollutant(String code, String name, String unit) {
        return jdbc.sql("INSERT INTO pollutants (code, name, unit) VALUES (:code, :name, :unit) RETURNING id")
                .param("code", code)
                .param("name", name)
                .param("unit", unit)
                .query(Integer.class)
                .single();
    }

    private Integer insertStation(String name) {
        return jdbc.sql("INSERT INTO stations (name) VALUES (:name) RETURNING id")
                .param("name", name)
                .query(Integer.class)
                .single();
    }

    private void insertSensor(Integer stationId, Integer pollutantId) {
        jdbc.sql("INSERT INTO sensors (station_id, pollutant_id) VALUES (:station, :pollutant)")
                .param("station", stationId)
                .param("pollutant", pollutantId)
                .update();
    }
}
