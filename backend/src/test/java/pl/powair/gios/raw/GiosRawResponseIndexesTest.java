package pl.powair.gios.raw;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataMongoTest
@Testcontainers
@Import(GiosRawResponseIndexes.class)
class GiosRawResponseIndexesTest {

    @Container
    @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer(DockerImageName.parse("mongo:8.0"));

    @Autowired
    private MongoTemplate template;

    @Autowired
    private GiosRawResponseIndexes indexes;

    @Test
    void createsEndpointAndFetchedAtIndex() {
        indexes.setIndexes();

        IndexInfo index = find("endpoint_fetchedAt");
        assertThat(index.getIndexFields()).containsExactly(
                IndexField.create("endpoint", Sort.Direction.ASC),
                IndexField.create("fetchedAt", Sort.Direction.DESC));
        assertThat(index.getExpireAfter()).isEmpty();
    }

    @Test
    void createsTtlIndexOnFetchedAt() {
        indexes.setIndexes();

        IndexInfo index = find("fetchedAt_ttl");
        assertThat(index.getIndexFields()).containsExactly(IndexField.create("fetchedAt", Sort.Direction.ASC));
        assertThat(index.getExpireAfter()).contains(Duration.ofDays(90));
    }

    @Test
    void runningTwiceKeepsTheSameIndexes() {
        indexes.setIndexes();
        List<String> first = indexNames();

        indexes.setIndexes();

        assertThat(indexNames()).containsExactlyInAnyOrderElementsOf(first)
                .containsExactlyInAnyOrder("_id_", "endpoint_fetchedAt", "fetchedAt_ttl");
    }

    private IndexInfo find(String name) {
        return template.indexOps(GiosRawResponseDocument.class).getIndexInfo().stream()
                .filter(index -> index.getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("index " + name + " not found"));
    }

    private List<String> indexNames() {
        return template.indexOps(GiosRawResponseDocument.class).getIndexInfo().stream()
                .map(IndexInfo::getName)
                .toList();
    }
}
