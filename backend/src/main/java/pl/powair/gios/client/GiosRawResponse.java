package pl.powair.gios.client;

import java.time.Instant;
import java.util.Map;

public record GiosRawResponse(
        String endpoint,
        Map<String, Object> params,
        Integer httpStatus,
        String body,
        Instant fetchedAt,
        String error
) {

    public GiosRawResponse(String endpoint, Map<String, Object> params, int httpStatus, String body, Instant fetchedAt) {
        this(endpoint, params, httpStatus, body, fetchedAt, null);
    }

    public static GiosRawResponse noResponse(String endpoint, Map<String, Object> params, String error, Instant fetchedAt) {
        return new GiosRawResponse(endpoint, params, null, null, fetchedAt, error);
    }

    public boolean isSuccess() {
        return httpStatus != null && httpStatus >= 200 && httpStatus < 300;
    }

    public String describeFailure() {
        return httpStatus == null ? "no response (" + error + ")" : "HTTP " + httpStatus;
    }
}
