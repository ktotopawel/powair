package pl.powair.gios.raw;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
public class GiosRawResponseIndexes {

    static final Duration RETENTION = Duration.ofDays(90);

    private final MongoTemplate template;

    @EventListener(ApplicationReadyEvent.class)
    public void setIndexes() {
        IndexOperations ops = template.indexOps(GiosRawResponseDocument.class);

        ops.createIndex(new Index()
                .on("endpoint", Sort.Direction.ASC)
                .on("fetchedAt", Sort.Direction.DESC)
                .named("endpoint_fetchedAt"));

        ops.createIndex(new Index()
                .on("fetchedAt", Sort.Direction.ASC)
                .expire(RETENTION)
                .named("fetchedAt_ttl"));
    }
}
