package pl.powair.gios.client;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
public class GiosClient {

    public static final int PAGE_SIZE = 500;
    public static final String CURRENT_DATA_ENDPOINT = "data/getData";

    private final RestClient restClient;
    private final GiosRateLimiter metadataRateLimiter;
    private final GiosRateLimiter dataRateLimiter;
    private final Clock clock;

    public GiosClient(RestClient restClient,
                      GiosRateLimiter metadataRateLimiter,
                      GiosRateLimiter dataRateLimiter,
                      Clock clock) {
        this.restClient = restClient;
        this.metadataRateLimiter = metadataRateLimiter;
        this.dataRateLimiter = dataRateLimiter;
        this.clock = clock;
    }

    public GiosRawResponse fetchStations(int page) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("page", page);
        params.put("size", PAGE_SIZE);
        return fetch(metadataRateLimiter, Level.INFO,
                "station/findAll", "/station/findAll?page={page}&size={size}", params);
    }

    public GiosRawResponse fetchSensors(int stationId, int page) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("stationId", stationId);
        params.put("page", page);
        params.put("size", PAGE_SIZE);
        return fetch(metadataRateLimiter, Level.INFO,
                "station/sensors", "/station/sensors/{stationId}?page={page}&size={size}", params);
    }

    public GiosRawResponse fetchCurrentData(int sensorId, int size) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sensorId", sensorId);
        params.put("size", size);
        return fetch(dataRateLimiter, Level.DEBUG,
                CURRENT_DATA_ENDPOINT, "/data/getData/{sensorId}?size={size}", params);
    }

    private GiosRawResponse fetch(GiosRateLimiter rateLimiter, Level logLevel,
                                  String endpoint, String uriTemplate, Map<String, Object> params) {
        rateLimiter.acquire();
        Instant sentAt = clock.instant();
        log.atLevel(logLevel).log("GIOŚ request {} {}", endpoint, params);
        GiosRawResponse response;
        try {
            response = restClient.get()
                    .uri(uriTemplate, params)
                    .exchange((_, httpResponse) -> new GiosRawResponse(
                            endpoint,
                            params,
                            httpResponse.getStatusCode().value(),
                            new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8),
                            clock.instant()));
        } catch (ResourceAccessException e) {
            response = GiosRawResponse.noResponse(endpoint, params, e.getMessage(), clock.instant());
        }
        log.atLevel(logLevel).log("GIOŚ response {} {}: {} in {} ms", endpoint, params,
                response.isSuccess() ? "HTTP " + response.httpStatus() : response.describeFailure(),
                Duration.between(sentAt, response.fetchedAt()).toMillis());
        return response;
    }
}
