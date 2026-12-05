package pl.powair.gios.raw;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class GiosRawResponseIndexes {

    static final Duration RETENTION = Duration.ofDays(90);

    private final MongoTemplate template;

    @EventListener(ApplicationReadyEvent.class)
    public void setIndexes() {
        IndexOperations ops = template.indexOps(GiosRawResponseDocument.class);

        createIndex(ops, new Index()
                .on("endpoint", Sort.Direction.ASC)
                .on("fetchedAt", Sort.Direction.DESC)
                .named("endpoint_fetchedAt"));

        createIndex(ops, new Index()
                .on("fetchedAt", Sort.Direction.ASC)
                .expire(RETENTION)
                .named("fetchedAt_ttl"));
    }

    private void createIndex(IndexOperations ops, Index index) {
        try {
            ops.createIndex(index);
        } catch (DataAccessException e) {
            log.error("Could not create MongoDB index {} on gios_raw_responses; raw responses are still saved without it",
                    index.getIndexOptions().get("name"), e);
        }
    }
}
