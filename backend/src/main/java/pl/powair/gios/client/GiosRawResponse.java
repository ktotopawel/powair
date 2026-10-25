package pl.powair.gios.client;

import java.time.Instant;
import java.util.Map;

public record GiosRawResponse(
        String endpoint,
        Map<String, Object> params,
        int httpStatus,
        String body,
        Instant fetchedAt
) {

    public boolean isSuccess() {
        return httpStatus >= 200 && httpStatus < 300;
    }
}
