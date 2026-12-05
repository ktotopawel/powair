package pl.powair.station.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pl.powair.station.Station;

import java.util.List;

public interface StationRepository extends JpaRepository<Station, Integer> {

    String SEARCH_FILTER = """
            FROM stations s
            WHERE (:includeInactive OR s.is_active)
              AND (CAST(:q AS text) IS NULL
                   OR unaccent(lower(s.name)) LIKE '%' || unaccent(lower(CAST(:q AS text))) || '%')
              AND (CAST(:city AS text) IS NULL
                   OR unaccent(lower(s.city)) LIKE '%' || unaccent(lower(CAST(:city AS text))) || '%')
              AND (CAST(:voivodeship AS text) IS NULL
                   OR lower(s.voivodeship) = lower(CAST(:voivodeship AS text)))
            """;

    @Query(value = "SELECT s.* " + SEARCH_FILTER + " ORDER BY s.name, s.id",
            countQuery = "SELECT count(*) " + SEARCH_FILTER,
            nativeQuery = true)
    Page<Station> search(@Param("q") String q,
                         @Param("city") String city,
                         @Param("voivodeship") String voivodeship,
                         @Param("includeInactive") boolean includeInactive,
                         Pageable pageable);

    @Query(value = """
            SELECT DISTINCT voivodeship
            FROM stations
            WHERE is_active AND voivodeship IS NOT NULL
            ORDER BY voivodeship
            """, nativeQuery = true)
    List<String> findActiveVoivodeships();
}
