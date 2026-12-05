package pl.powair.gios.client;

import lombok.extern.slf4j.Slf4j;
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

    private final RestClient restClient;
    private final GiosRateLimiter metadataRateLimiter;
    private final Clock clock;

    public GiosClient(RestClient restClient, GiosRateLimiter metadataRateLimiter, Clock clock) {
        this.restClient = restClient;
        this.metadataRateLimiter = metadataRateLimiter;
        this.clock = clock;
    }

    public GiosRawResponse fetchStations(int page) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("page", page);
        params.put("size", PAGE_SIZE);
        return fetchMetadata("station/findAll", "/station/findAll?page={page}&size={size}", params);
    }

    public GiosRawResponse fetchSensors(int stationId) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("stationId", stationId);
        params.put("page", 0);
        params.put("size", PAGE_SIZE);
        return fetchMetadata("station/sensors", "/station/sensors/{stationId}?page={page}&size={size}", params);
    }

    private GiosRawResponse fetchMetadata(String endpoint, String uriTemplate, Map<String, Object> params) {
        metadataRateLimiter.acquire();
        Instant sentAt = clock.instant();
        log.info("GIOŚ request {} {}", endpoint, params);
        GiosRawResponse response = restClient.get()
                .uri(uriTemplate, params)
                .exchange((request, httpResponse) -> new GiosRawResponse(
                        endpoint,
                        params,
                        httpResponse.getStatusCode().value(),
                        new String(httpResponse.getBody().readAllBytes(), StandardCharsets.UTF_8),
                        clock.instant()));
        log.info("GIOŚ response {} {}: HTTP {} in {} ms", endpoint, params, response.httpStatus(),
                Duration.between(sentAt, response.fetchedAt()).toMillis());
        return response;
    }
}
