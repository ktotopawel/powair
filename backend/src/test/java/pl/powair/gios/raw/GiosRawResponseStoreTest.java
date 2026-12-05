package pl.powair.gios.raw;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pl.powair.gios.client.GiosRawResponse;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class GiosRawResponseStoreTest {

    private static final Instant FETCHED_AT = Instant.parse("2026-10-25T12:00:00Z");

    @Mock
    private GiosRawResponseRepository repository;

    @InjectMocks
    private GiosRawResponseStore store;

    @Test
    void copiesResponseMetadataIntoDocument() {
        Map<String, Object> params = Map.of("stationId", 814, "page", 0, "size", 500);
        GiosRawResponse raw = new GiosRawResponse("station/sensors", params, 200, "{\"totalPages\":1}", FETCHED_AT);

        store.save(raw, "run-1");

        GiosRawResponseDocument saved = captureSaved();
        assertThat(saved.id()).isNull();
        assertThat(saved.endpoint()).isEqualTo("station/sensors");
        assertThat(saved.params()).isEqualTo(params);
        assertThat(saved.httpStatus()).isEqualTo(200);
        assertThat(saved.fetchedAt()).isEqualTo(FETCHED_AT);
        assertThat(saved.importRunId()).isEqualTo("run-1");
    }

    @Test
    void storesJsonBodyAsDocument() throws IOException {
        GiosRawResponse raw = new GiosRawResponse("station/sensors", Map.of(), 200, sample("station-sensors-814.json"), FETCHED_AT);

        store.save(raw, "run-1");

        GiosRawResponseDocument saved = captureSaved();
        assertThat(saved.rawBody()).isNull();
        org.bson.Document payload = saved.payload();
        assertThat(payload.getInteger("totalPages")).isEqualTo(1);
        List<org.bson.Document> sensors = payload.getList("Lista stanowisk pomiarowych dla podanej stacji", org.bson.Document.class);
        assertThat(sensors).hasSize(20);
        assertThat(sensors.getFirst().getInteger("Identyfikator stanowiska")).isEqualTo(5357);
        assertThat(sensors.getFirst().getString("Wskaźnik")).isEqualTo("arsen w PM10");
    }

    @Test
    void storesJsonErrorBodyWithItsStatus() {
        String body = "{\"error_code\":\"API-ERR-100003\"}";
        GiosRawResponse raw = new GiosRawResponse("data/getData", Map.of(), 400, body, FETCHED_AT);

        store.save(raw, "run-1");

        GiosRawResponseDocument saved = captureSaved();
        assertThat(saved.httpStatus()).isEqualTo(400);
        assertThat(saved.payload().getString("error_code")).isEqualTo("API-ERR-100003");
    }

    @Test
    void savesNonJsonErrorBodyWithoutThrowing() {
        GiosRawResponse raw = new GiosRawResponse("station/sensors", Map.of(), 502, "<html>Bad Gateway</html>", FETCHED_AT);

        assertThatNoException().isThrownBy(() -> store.save(raw, "run-1"));

        GiosRawResponseDocument saved = captureSaved();
        assertThat(saved.httpStatus()).isEqualTo(502);
        assertThat(saved.payload()).isNull();
        assertThat(saved.rawBody()).isEqualTo("<html>Bad Gateway</html>");
    }

    @Test
    void savesEmptyBodyWithoutThrowing() {
        GiosRawResponse raw = new GiosRawResponse("station/sensors", Map.of(), 503, "", FETCHED_AT);

        assertThatNoException().isThrownBy(() -> store.save(raw, "run-1"));

        GiosRawResponseDocument saved = captureSaved();
        assertThat(saved.payload()).isNull();
        assertThat(saved.rawBody()).isEmpty();
    }

    @Test
    void savesCallWithoutResponseWithItsError() {
        Map<String, Object> params = Map.of("stationId", 814, "page", 0, "size", 500);
        GiosRawResponse raw = GiosRawResponse.noResponse("station/sensors", params, "Read timed out", FETCHED_AT);

        assertThatNoException().isThrownBy(() -> store.save(raw, "run-1"));

        GiosRawResponseDocument saved = captureSaved();
        assertThat(saved.httpStatus()).isNull();
        assertThat(saved.payload()).isNull();
        assertThat(saved.rawBody()).isNull();
        assertThat(saved.error()).isEqualTo("Read timed out");
        assertThat(saved.params()).isEqualTo(params);
        assertThat(saved.importRunId()).isEqualTo("run-1");
    }

    private GiosRawResponseDocument captureSaved() {
        ArgumentCaptor<GiosRawResponseDocument> captor = ArgumentCaptor.forClass(GiosRawResponseDocument.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    private String sample(String file) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/gios/" + file)) {
            assertThat(in).as("test resource /gios/%s", file).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
