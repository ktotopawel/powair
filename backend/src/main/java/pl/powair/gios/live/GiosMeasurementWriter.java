package pl.powair.gios.live;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Repository
@RequiredArgsConstructor
public class GiosMeasurementWriter {

    private final JdbcClient jdbc;

    public List<SensorToPoll> findSensorsToPoll(String voivodeship) {
        String sql = """
                SELECT s.id, s.external_id, s.code,
                       (SELECT max(m.measured_at) FROM measurements m WHERE m.sensor_id = s.id) AS latest_measured_at
                FROM sensors s
                JOIN stations st ON st.id = s.station_id
                WHERE s.external_id IS NOT NULL
                  AND st.is_active
                """;
        JdbcClient.StatementSpec statement;
        if (voivodeship == null) {
            statement = jdbc.sql(sql + "ORDER BY s.id");
        } else {
            statement = jdbc.sql(sql + "AND upper(st.voivodeship) = upper(:voivodeship) ORDER BY s.id")
                    .param("voivodeship", voivodeship);
        }
        return statement
                .query((rs, _) -> new SensorToPoll(
                        rs.getInt("id"),
                        rs.getInt("external_id"),
                        rs.getString("code"),
                        toInstant(rs.getObject("latest_measured_at", OffsetDateTime.class))))
                .list();
    }

    public Map<Integer, SensorToPoll> findAllSensorsByExternalId() {
        return jdbc.sql("SELECT id, external_id, code FROM sensors WHERE external_id IS NOT NULL")
                .query((rs, _) -> new SensorToPoll(rs.getInt("id"), rs.getInt("external_id"), rs.getString("code"), null))
                .list()
                .stream()
                .collect(Collectors.toMap(SensorToPoll::externalId, Function.identity()));
    }

    public Optional<Integer> findLiveSourceId() {
        return jdbc.sql("SELECT id FROM data_sources WHERE source_type = 'live_api' ORDER BY id LIMIT 1")
                .query(Integer.class)
                .optional();
    }

    @Transactional
    public List<Long> save(SensorToPoll sensor, LiveData data, int dataSourceId) {
        List<Long> insertedIds = new ArrayList<>();
        for (LiveRow row : data.rows()) {
            jdbc.sql("""
                            INSERT INTO measurements (sensor_id, data_source_id, measured_at, value)
                            VALUES (:sensorId, :dataSourceId, :measuredAt, :value)
                            ON CONFLICT (sensor_id, measured_at) DO NOTHING
                            RETURNING id
                            """)
                    .param("sensorId", sensor.id())
                    .param("dataSourceId", dataSourceId)
                    .param("measuredAt", OffsetDateTime.ofInstant(row.measuredAt(), ZoneOffset.UTC))
                    .param("value", row.value())
                    .query(Long.class)
                    .optional()
                    .ifPresent(insertedIds::add);
        }

        if (data.sensorCode() != null && !data.sensorCode().equals(sensor.code())) {
            assignCode(sensor, data.sensorCode());
        }
        return insertedIds;
    }

    private void assignCode(SensorToPoll sensor, String code) {
        Averaging averaging = Averaging.fromSensorCode(code);
        if (averaging == null) {
            log.warn("GIOŚ sensor {} has code {} with an unknown averaging suffix, averaging stays unknown",
                    sensor.externalId(), code);
        }

        int updated = jdbc.sql("""
                        UPDATE sensors
                        SET code = :code, averaging = CAST(:averaging AS averaging_period)
                        WHERE id = :id
                          AND code IS NULL
                          AND NOT EXISTS (SELECT 1 FROM sensors WHERE code = :code)
                        """)
                .param("code", code)
                .param("averaging", averaging == null ? null : averaging.dbValue(), Types.VARCHAR)
                .param("id", sensor.id())
                .update();

        if (updated == 0) {
            String currentCode = jdbc.sql("SELECT code FROM sensors WHERE id = :id")
                    .param("id", sensor.id())
                    .query(String.class)
                    .optional()
                    .orElse(null);
            if (code.equals(currentCode)) {
                return;
            }
            if (currentCode != null) {
                log.warn("GIOŚ sensor {} already has code {}, GIOŚ now sends {}; keeping the stored code",
                        sensor.externalId(), currentCode, code);
            } else {
                log.warn("Code {} sent for GIOŚ sensor {} already belongs to another sensor; leaving this sensor without a code",
                        code, sensor.externalId());
            }
        }
    }

    private static Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
