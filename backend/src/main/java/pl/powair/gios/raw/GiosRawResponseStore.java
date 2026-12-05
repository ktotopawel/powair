package pl.powair.gios.raw;

import lombok.RequiredArgsConstructor;
import org.bson.BSONException;
import org.bson.Document;
import org.bson.json.JsonParseException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;
import pl.powair.gios.client.GiosRawResponse;

import java.util.Optional;
import java.util.stream.Stream;


@Component
@RequiredArgsConstructor
public class GiosRawResponseStore {
    private final GiosRawResponseRepository repository;
    private final MongoTemplate template;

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

    public Stream<GiosRawResponseDocument> streamSuccessfulOldestFirst(String endpoint) {
        Query query = Query.query(Criteria.where("endpoint").is(endpoint).and("httpStatus").gte(200).lt(300))
                .with(Sort.by(Sort.Direction.ASC, "fetchedAt"));
        return template.stream(query, GiosRawResponseDocument.class);
    }
}
