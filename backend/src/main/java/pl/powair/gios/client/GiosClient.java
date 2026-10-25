package pl.powair.gios.client;

import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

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
        return restClient.get()
                .uri(uriTemplate, params)
                .exchange((request, response) -> new GiosRawResponse(
                        endpoint,
                        params,
                        response.getStatusCode().value(),
                        new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8),
                        clock.instant()));
    }
}
