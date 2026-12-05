package pl.powair.gios.raw;

import lombok.RequiredArgsConstructor;
import org.bson.BSONException;
import org.bson.Document;
import org.bson.json.JsonParseException;
import org.springframework.stereotype.Component;
import pl.powair.gios.client.GiosRawResponse;

import java.util.Optional;


@Component
@RequiredArgsConstructor
public class GiosRawResponseStore {
    private final GiosRawResponseRepository repository;

    public GiosRawResponseDocument save(GiosRawResponse raw, String importRunId) {
        Document payload = null;
        String rawBody = null;
        if (raw.body() != null) {
            try {
                payload = Document.parse(raw.body());
            } catch (JsonParseException | BSONException e) {
                rawBody = raw.body();
            }
        }

        return repository.save(new GiosRawResponseDocument(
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

    public Optional<GiosRawResponseDocument> findById(String id) {
        return repository.findById(id);
    }
}
