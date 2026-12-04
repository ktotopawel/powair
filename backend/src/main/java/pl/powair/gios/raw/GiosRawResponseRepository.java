package pl.powair.gios.raw;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface GiosRawResponseRepository extends MongoRepository<GiosRawResponseDocument, String> {
}
