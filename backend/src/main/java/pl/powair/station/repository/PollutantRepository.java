package pl.powair.station.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pl.powair.station.Pollutant;

import java.util.List;

public interface PollutantRepository extends JpaRepository<Pollutant, Integer> {

    @Query("""
            SELECT DISTINCT p
            FROM Sensor s JOIN s.pollutant p
            WHERE s.station.id = :stationId
            ORDER BY p.code
            """)
    List<Pollutant> findMeasuredAtStation(@Param("stationId") Integer stationId);
}
