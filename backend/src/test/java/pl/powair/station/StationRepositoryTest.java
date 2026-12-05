package pl.powair.station;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import pl.powair.station.repository.StationRepository;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class StationRepositoryTest {

    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 100);

    private static final List<String> ACTIVE_NAMES_IN_ORDER = List.of(
            "Katowice, ul. Kossutha",
            "Kraków, al. Krasińskiego",
            "Kraków, ul. Bujaka",
            "Łódź, ul. Czernika",
            "Łódź, ul. Gdańska",
            "Sosnowiec, ul. Lubelska",
            "Stacja bez adresu",
            "Wrocław, ul. Korzeniowskiego",
            "Zabrze, ul. Skłodowskiej",
            "Żywiec, ul. Kopernika"
    );

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:18.6-alpine"));

    @Autowired
    private StationRepository repository;

    @Autowired
    private DataSource dataSource;

    private JdbcClient jdbc;

    @BeforeEach
    void insertStations() {
        jdbc = JdbcClient.create(dataSource);
        insertStation("Żywiec, ul. Kopernika", "Żywiec", "ŚLĄSKIE", true);
        insertStation("Łódź, ul. Gdańska", "Łódź", "ŁÓDZKIE", true);
        insertStation("Kraków, ul. Bujaka", "Kraków", "MAŁOPOLSKIE", true);
        insertStation("Katowice, ul. Wrocławska", "Katowice", "ŚLĄSKIE", false);
        insertStation("Zabrze, ul. Skłodowskiej", "Zabrze", "ŚLĄSKIE", true);
        insertStation("Łódź, ul. Czernika", "Łódź", "ŁÓDZKIE", true);
        insertStation("Wrocław, ul. Korzeniowskiego", "Wrocław", "DOLNOŚLĄSKIE", true);
        insertStation("Stacja bez adresu", null, null, true);
        insertStation("Katowice, ul. Kossutha", "Katowice", "ŚLĄSKIE", true);
        insertStation("Białystok, ul. Warszawska", "Białystok", "PODLASKIE", false);
        insertStation("Sosnowiec, ul. Lubelska", "Sosnowiec", "ŚLĄSKIE", true);
        insertStation("Kraków, al. Krasińskiego", "Kraków", "MAŁOPOLSKIE", true);
    }

    @Test
    void withoutFiltersReturnsActiveStationsInPolishAlphabeticalOrder() {
        Page<Station> page = search(null, null, null, false);

        assertThat(names(page)).containsExactlyElementsOf(ACTIVE_NAMES_IN_ORDER);
        assertThat(page.getTotalElements()).isEqualTo(10);
    }

    @Test
    void includeInactiveAlsoReturnsInactiveStations() {
        Page<Station> page = search(null, null, null, true);

        assertThat(page.getTotalElements()).isEqualTo(12);
        assertThat(names(page)).contains("Katowice, ul. Wrocławska", "Białystok, ul. Warszawska");
        assertThat(names(page).getFirst()).isEqualTo("Białystok, ul. Warszawska");
    }

    @ParameterizedTest
    @ValueSource(strings = {"lodz", "LODZ", "Łódź", "ŁÓDŹ", "ódź"})
    void nameSearchIgnoresCaseAndPolishDiacritics(String q) {
        Page<Station> page = search(q, null, null, false);

        assertThat(names(page)).containsExactly("Łódź, ul. Czernika", "Łódź, ul. Gdańska");
    }

    @Test
    void nameSearchMatchesAnyPartOfTheName() {
        Page<Station> page = search("sklodowskiej", null, null, false);

        assertThat(names(page)).containsExactly("Zabrze, ul. Skłodowskiej");
    }

    @Test
    void nameSearchSkipsInactiveStationsByDefault() {
        assertThat(search("wroclawska", null, null, false).getTotalElements()).isZero();
        assertThat(names(search("wroclawska", null, null, true))).containsExactly("Katowice, ul. Wrocławska");
    }

    @ParameterizedTest
    @ValueSource(strings = {"krakow", "KRAKÓW", "krak"})
    void cityFilterIsContainsIgnoringCaseAndPolishDiacritics(String city) {
        Page<Station> page = search(null, city, null, false);

        assertThat(names(page)).containsExactly("Kraków, al. Krasińskiego", "Kraków, ul. Bujaka");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ŚLĄSKIE", "śląskie", "Śląskie"})
    void voivodeshipFilterIgnoresCase(String voivodeship) {
        Page<Station> page = search(null, null, voivodeship, false);

        assertThat(names(page)).containsExactly(
                "Katowice, ul. Kossutha",
                "Sosnowiec, ul. Lubelska",
                "Zabrze, ul. Skłodowskiej",
                "Żywiec, ul. Kopernika"
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"ŚLĄ", "SLASKIE"})
    void voivodeshipFilterIsAnExactMatch(String voivodeship) {
        assertThat(search(null, null, voivodeship, false).getTotalElements()).isZero();
    }

    @Test
    void voivodeshipFilterDoesNotMatchOtherVoivodeshipsContainingIt() {
        Page<Station> page = search(null, null, "DOLNOŚLĄSKIE", false);

        assertThat(names(page)).containsExactly("Wrocław, ul. Korzeniowskiego");
    }

    @Test
    void voivodeshipAndCityFiltersCombine() {
        assertThat(names(search(null, "katowice", "ŚLĄSKIE", false)))
                .containsExactly("Katowice, ul. Kossutha");
        assertThat(names(search(null, "katowice", "ŚLĄSKIE", true)))
                .containsExactly("Katowice, ul. Kossutha", "Katowice, ul. Wrocławska");
    }

    @Test
    void nameAndCityFiltersCombine() {
        assertThat(names(search("kopernika", "zywiec", null, false))).containsExactly("Żywiec, ul. Kopernika");
        assertThat(search("kopernika", "krakow", null, false).getTotalElements()).isZero();
    }

    @Test
    void allFiltersCombine() {
        assertThat(names(search("czernika", "lodz", "ŁÓDZKIE", false))).containsExactly("Łódź, ul. Czernika");
        assertThat(search("czernika", "lodz", "ŚLĄSKIE", false).getTotalElements()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"_", "%", "%%", "k_t", "a%a", "\\"})
    void likeWildcardsInNameSearchAreTreatedAsPlainText(String q) {
        assertThat(search(q, null, null, true).getTotalElements()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"_", "%", "k_ak"})
    void likeWildcardsInCityFilterAreTreatedAsPlainText(String city) {
        assertThat(search(null, city, null, true).getTotalElements()).isZero();
    }

    @Test
    void nameWithWildcardCharactersIsFoundByThem() {
        insertStation("Stacja_testowa 100%", "Gdzieś", "ŚLĄSKIE", true);

        assertThat(names(search("_", null, null, false))).containsExactly("Stacja_testowa 100%");
        assertThat(names(search("100%", null, null, false))).containsExactly("Stacja_testowa 100%");
    }

    @Test
    void noMatchGivesAnEmptyPage() {
        Page<Station> page = search("nie ma takiej stacji", null, null, false);

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getTotalPages()).isZero();
    }

    @Test
    void pagesSplitTheOrderedListWithoutGapsOrRepeats() {
        Page<Station> first = repository.search(null, null, null, false, PageRequest.of(0, 4));
        Page<Station> second = repository.search(null, null, null, false, PageRequest.of(1, 4));
        Page<Station> third = repository.search(null, null, null, false, PageRequest.of(2, 4));

        List<String> all = new ArrayList<>();
        all.addAll(names(first));
        all.addAll(names(second));
        all.addAll(names(third));

        assertThat(all).containsExactlyElementsOf(ACTIVE_NAMES_IN_ORDER);
        assertThat(first.getTotalElements()).isEqualTo(10);
        assertThat(first.getTotalPages()).isEqualTo(3);
        assertThat(third.getContent()).hasSize(2);
    }

    @Test
    void pageAfterTheLastOneIsEmptyButKeepsTotals() {
        Page<Station> page = repository.search(null, null, null, false, PageRequest.of(5, 4));

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isEqualTo(10);
    }

    @Test
    void stationsWithTheSameNameAreOrderedById() {
        Integer firstId = insertStation("Duplikat", "Gdzieś", "ŚLĄSKIE", true);
        Integer secondId = insertStation("Duplikat", "Gdzieś", "ŚLĄSKIE", true);

        Page<Station> page = search("duplikat", null, null, false);

        assertThat(page.getContent()).extracting(Station::getId).containsExactly(firstId, secondId);
    }

    @Test
    void voivodeshipsAreDistinctNonNullAndInPolishOrder() {
        assertThat(repository.findVoivodeships())
                .containsExactly("DOLNOŚLĄSKIE", "ŁÓDZKIE", "MAŁOPOLSKIE", "PODLASKIE", "ŚLĄSKIE");
    }

    @Test
    void voivodeshipWithOnlyInactiveStationsIsIncluded() {
        assertThat(repository.findVoivodeships()).contains("PODLASKIE");
    }

    private Page<Station> search(String q, String city, String voivodeship, boolean includeInactive) {
        return repository.search(q, city, voivodeship, includeInactive, FIRST_PAGE);
    }

    private static List<String> names(Page<Station> page) {
        return page.getContent().stream().map(Station::getName).toList();
    }

    private Integer insertStation(String name, String city, String voivodeship, boolean active) {
        return jdbc.sql("""
                        INSERT INTO stations (name, city, voivodeship, is_active)
                        VALUES (:name, :city, :voivodeship, :active)
                        RETURNING id
                        """)
                .param("name", name)
                .param("city", city)
                .param("voivodeship", voivodeship)
                .param("active", active)
                .query(Integer.class)
                .single();
    }
}
