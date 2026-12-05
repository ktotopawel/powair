package pl.powair.measurement;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pl.powair.measurement.dto.CurrentValue;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class CurrentValueRepository {

    private final JdbcClient jdbc;

    public List<CurrentValue> findLatestPerPollutant(int stationId) {
        return jdbc.sql("""
                        SELECT DISTINCT ON (p.code)
                               p.code, p.name, p.unit,
                               m.value, m.measured_at,
                               CASE WHEN m.measured_at IS NULL THEN NULL ELSE s.averaging::text END AS averaging,
                               ds.source_type::text AS source
                        FROM sensors s
                        JOIN pollutants p ON p.id = s.pollutant_id
                        LEFT JOIN LATERAL (
                            SELECT value, measured_at, data_source_id
                            FROM measurements
                            WHERE sensor_id = s.id
                            ORDER BY measured_at DESC
                            LIMIT 1
                        ) m ON true
                        LEFT JOIN data_sources ds ON ds.id = m.data_source_id
                        WHERE s.station_id = :stationId
                        ORDER BY p.code,
                                 m.measured_at DESC NULLS LAST,
                                 s.averaging NULLS LAST,
                                 s.id
                        """)
                .param("stationId", stationId)
                .query((rs, _) -> {
                    OffsetDateTime measuredAt = rs.getObject("measured_at", OffsetDateTime.class);
                    return new CurrentValue(
                            rs.getString("code"),
                            rs.getString("name"),
                            rs.getString("unit"),
                            rs.getBigDecimal("value"),
                            measuredAt == null ? null : measuredAt.toInstant(),
                            rs.getString("averaging"),
                            rs.getString("source"));
                })
                .list();
    }
}
