package pl.powair.gios.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GiosClientTest {

    private static final String BASE_URL = "https://gios.test/pjp-api/v1/rest";
    private static final Instant NOW = Instant.parse("2026-10-25T12:00:00Z");

    private MockRestServiceServer server;
    private final List<Duration> sleeps = new ArrayList<>();
    private final List<Duration> dataSleeps = new ArrayList<>();
    private GiosClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        GiosRateLimiter limiter = new GiosRateLimiter(Duration.ofSeconds(30), () -> 0L, sleeps::add);
        GiosRateLimiter dataLimiter = new GiosRateLimiter(Duration.ofMillis(50), () -> 0L, dataSleeps::add);
        client = new GiosClient(builder.build(), limiter, dataLimiter, clock);
    }

    @Test
    void fetchesFirstStationPageWithZeroBasedIndex() {
        server.expect(requestTo(BASE_URL + "/station/findAll?page=0&size=500"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"Lista stacji pomiarowych\":[]}", MediaType.APPLICATION_JSON));

        GiosRawResponse response = client.fetchStations(0);

        server.verify();
        assertThat(response.endpoint()).isEqualTo("station/findAll");
        assertThat(response.params()).containsEntry("page", 0).containsEntry("size", 500);
        assertThat(response.httpStatus()).isEqualTo(200);
        assertThat(response.isSuccess()).isTrue();
        assertThat(response.body()).isEqualTo("{\"Lista stacji pomiarowych\":[]}");
        assertThat(response.fetchedAt()).isEqualTo(NOW);
    }

    @Test
    void fetchesSensorsOfStation() {
        server.expect(requestTo(BASE_URL + "/station/sensors/814?page=0&size=500"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        GiosRawResponse response = client.fetchSensors(814, 0);

        server.verify();
        assertThat(response.endpoint()).isEqualTo("station/sensors");
        assertThat(response.params()).containsEntry("stationId", 814);
    }

    @Test
    void returnsErrorResponsesInsteadOfThrowing() {
        server.expect(requestTo(BASE_URL + "/station/sensors/1?page=0&size=500"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("upstream down"));

        GiosRawResponse response = client.fetchSensors(1, 0);

        assertThat(response.httpStatus()).isEqualTo(500);
        assertThat(response.isSuccess()).isFalse();
        assertThat(response.body()).isEqualTo("upstream down");
    }

    @Test
    void requestsTheGivenSensorPage() {
        server.expect(requestTo(BASE_URL + "/station/sensors/814?page=1&size=500"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        GiosRawResponse response = client.fetchSensors(814, 1);

        server.verify();
        assertThat(response.params()).containsEntry("page", 1);
    }

    @Test
    void returnsRecordWithoutStatusWhenNoResponseArrives() {
        server.expect(requestTo(BASE_URL + "/station/sensors/814?page=0&size=500"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        GiosRawResponse response = client.fetchSensors(814, 0);

        assertThat(response.httpStatus()).isNull();
        assertThat(response.body()).isNull();
        assertThat(response.isSuccess()).isFalse();
        assertThat(response.error()).contains("Read timed out");
        assertThat(response.describeFailure()).startsWith("no response");
        assertThat(response.endpoint()).isEqualTo("station/sensors");
        assertThat(response.params()).containsEntry("stationId", 814);
        assertThat(response.fetchedAt()).isEqualTo(NOW);
    }

    @Test
    void keepsPolishCharactersInBody() {
        server.expect(requestTo(BASE_URL + "/station/findAll?page=0&size=500"))
                .andRespond(withSuccess("{\"Województwo\":\"ŚLĄSKIE\"}", MediaType.APPLICATION_JSON));

        assertThat(client.fetchStations(0).body()).isEqualTo("{\"Województwo\":\"ŚLĄSKIE\"}");
    }

    @Test
    void waitsForRateLimitBetweenMetadataRequests() {
        server.expect(requestTo(BASE_URL + "/station/findAll?page=0&size=500")).andRespond(withSuccess());
        server.expect(requestTo(BASE_URL + "/station/sensors/814?page=0&size=500")).andRespond(withSuccess());

        client.fetchStations(0);
        client.fetchSensors(814, 0);

        assertThat(sleeps).containsExactly(Duration.ofSeconds(30));
    }

    @Test
    void fetchesCurrentDataOfSensor() {
        server.expect(requestTo(BASE_URL + "/data/getData/5376?size=4"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"Lista danych pomiarowych\":[]}", MediaType.APPLICATION_JSON));

        GiosRawResponse response = client.fetchCurrentData(5376, 4);

        server.verify();
        assertThat(response.endpoint()).isEqualTo("data/getData");
        assertThat(response.params()).containsEntry("sensorId", 5376).containsEntry("size", 4);
        assertThat(response.httpStatus()).isEqualTo(200);
    }

    @Test
    void keepsManualSensorErrorBody() {
        server.expect(requestTo(BASE_URL + "/data/getData/5377?size=72"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("{\"error_code\":\"API-ERR-100003\"}"));

        GiosRawResponse response = client.fetchCurrentData(5377, 72);

        assertThat(response.httpStatus()).isEqualTo(400);
        assertThat(response.body()).contains("API-ERR-100003");
    }

    @Test
    void usesSeparateRateLimitersForMetadataAndData() {
        server.expect(requestTo(BASE_URL + "/station/findAll?page=0&size=500")).andRespond(withSuccess());
        server.expect(requestTo(BASE_URL + "/data/getData/1?size=4")).andRespond(withSuccess());
        server.expect(requestTo(BASE_URL + "/data/getData/2?size=4")).andRespond(withSuccess());

        client.fetchStations(0);
        client.fetchCurrentData(1, 4);
        client.fetchCurrentData(2, 4);

        assertThat(sleeps).isEmpty();
        assertThat(dataSleeps).containsExactly(Duration.ofMillis(50));
    }
}
