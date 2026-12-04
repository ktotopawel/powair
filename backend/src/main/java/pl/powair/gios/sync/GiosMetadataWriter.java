package pl.powair.gios.sync;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pl.powair.gios.dto.GiosSensor;
import pl.powair.gios.dto.GiosStation;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Repository
@RequiredArgsConstructor
public class GiosMetadataWriter {

    private final JdbcClient jdbc;

    @Transactional
    public void upsertStations(List<GiosStation> stations) {
        for (GiosStation station : stations) {
            jdbc.sql("""
                            INSERT INTO stations (external_id, code, name, city, voivodeship, street, latitude, longitude, is_active)
                            VALUES (:externalId, :code, :name, :city, :voivodeship, :street, :latitude, :longitude, true)
                            ON CONFLICT (external_id) DO UPDATE SET
                                code        = EXCLUDED.code,
                                name        = EXCLUDED.name,
                                city        = EXCLUDED.city,
                                voivodeship = EXCLUDED.voivodeship,
                                street      = EXCLUDED.street,
                                latitude    = EXCLUDED.latitude,
                                longitude   = EXCLUDED.longitude,
                                is_active   = true
                            """)
                    .param("externalId", station.id())
                    .param("code", station.code())
                    .param("name", station.name())
                    .param("city", station.city())
                    .param("voivodeship", station.voivodeship())
                    .param("street", station.street())
                    .param("latitude", station.latitude())
                    .param("longitude", station.longitude())
                    .update();
        }
    }

    @Transactional
    public void upsertPollutants(List<GiosSensor> sensors) {
        Set<String> seenCodes = new HashSet<>();
        for (GiosSensor s : sensors) {
            if (!seenCodes.add(s.pollutantCode())) {
                continue;
            }
            jdbc.sql("""
                            INSERT INTO pollutants (code, name, unit)
                            VALUES (:code, :name, :unit)
                            ON CONFLICT (code) DO UPDATE SET
                                name = EXCLUDED.name,
                                unit = EXCLUDED.unit
                            """)
                    .param("code", s.pollutantCode())
                    .param("name", s.pollutantName())
                    .param("unit", PollutantUnits.unitFor(s.pollutantCode()))
                    .update();
        }
    }

    @Transactional
    public void upsertSensors(List<GiosSensor> sensors) {
        for (GiosSensor s : sensors) {
            jdbc.sql("""
                            INSERT INTO sensors (external_id, station_id, pollutant_id)
                            VALUES (
                                :externalId,
                                (SELECT id FROM stations WHERE external_id = :stationExternalId),
                                (SELECT id FROM pollutants WHERE code = :pollutantCode)
                            )
                            ON CONFLICT (external_id) DO UPDATE SET
                                station_id   = EXCLUDED.station_id,
                                pollutant_id = EXCLUDED.pollutant_id
                            """)
                    .param("externalId", s.id())
                    .param("stationExternalId", s.stationId())
                    .param("pollutantCode", s.pollutantCode())
                    .update();
        }
    }

    @Transactional
    public int deactivateStationsMissingFrom(Collection<Integer> externalIds) {
        if (externalIds.isEmpty()) {
            throw new IllegalArgumentException("Refusing to deactivate every station: the GIOŚ station list is empty");
        }
        return jdbc.sql("""
                        UPDATE stations SET is_active = false
                        WHERE is_active
                          AND external_id IS NOT NULL
                          AND external_id NOT IN (:externalIds)
                        """)
                .param("externalIds", externalIds)
                .update();
    }
}
