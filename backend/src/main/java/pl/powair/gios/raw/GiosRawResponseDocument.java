package pl.powair.gios.raw;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

@Document("gios_raw_responses")
public record GiosRawResponseDocument(
        @Id String id,
        String endpoint,
        Map<String, Object> params,
        Integer httpStatus,
        Instant fetchedAt,
        String importRunId,
        org.bson.Document payload,
        String rawBody,
        String error
) {

    public String bodyAsJson() {
        return payload != null ? payload.toJson() : rawBody;
    }

    public boolean isSuccess() {
        return httpStatus != null && httpStatus >= 200 && httpStatus < 300;
    }

    public String describeFailure() {
        return httpStatus == null ? "no response (" + error + ")" : "HTTP " + httpStatus;
    }
}
