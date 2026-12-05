package pl.powair.gios.raw;

import lombok.RequiredArgsConstructor;
import org.bson.BSONException;
import org.bson.Document;
import org.bson.json.JsonParseException;
import org.springframework.stereotype.Component;
import pl.powair.gios.client.GiosRawResponse;


@Component
@RequiredArgsConstructor
public class GiosRawResponseStore {
    private final GiosRawResponseRepository repository;

    public void save(GiosRawResponse raw, String importRunId) {
        Document payload = null;
        String rawBody = null;
        if (raw.body() != null) {
            try {
                payload = Document.parse(raw.body());
            } catch (JsonParseException | BSONException e) {
                rawBody = raw.body();
            }
        }

        repository.save(new GiosRawResponseDocument(
                null,
                raw.endpoint(),
                raw.params(),
                raw.httpStatus(),
                raw.fetchedAt(),
                importRunId,
                payload,
                rawBody,
                raw.error()
        ));
    }
}
