package pl.powair.gios.live;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import pl.powair.gios.dto.GiosMeasurement;
import pl.powair.gios.dto.GiosMeasurementListResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SequencedSet;
import java.util.Set;
import java.util.TreeSet;

@Slf4j
@Component
@RequiredArgsConstructor
public class GiosLiveDataParser {

    static final ZoneOffset GIOS_OFFSET = ZoneOffset.ofHours(1);
    private static final DateTimeFormatter GIOS_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JsonMapper jsonMapper;

    public LiveData parse(String body) {
        List<GiosMeasurement> measurements = readMeasurements(body);
        if (measurements.isEmpty()) {
            return new LiveData(null, List.of());
        }

        String sensorCode = singleSensorCode(measurements);
        List<Instant> instants = measurements.stream().map(m -> toInstant(m.date())).toList();
        Set<Instant> duplicated = duplicates(instants);
        if (!duplicated.isEmpty()) {
            log.warn("GIOŚ data for {} has duplicated labels {}, dropping those rows", sensorCode, duplicated);
        }

        List<LiveRow> rows = new ArrayList<>();
        for (int i = 0; i < measurements.size(); i++) {
            Instant measuredAt = instants.get(i);
            GiosMeasurement measurement = measurements.get(i);
            if (measurement.value() != null && !duplicated.contains(measuredAt)) {
                rows.add(new LiveRow(measuredAt, measurement.value()));
            }
        }
        return new LiveData(sensorCode, rows);
    }

    private List<GiosMeasurement> readMeasurements(String body) {
        if (body == null) {
            throw new GiosDataFormatException("GIOŚ data response has no body");
        }
        GiosMeasurementListResponse response;
        try {
            response = jsonMapper.readValue(body, GiosMeasurementListResponse.class);
        } catch (JacksonException e) {
            throw new GiosDataFormatException("GIOŚ data response is not valid JSON of the expected shape", e);
        }
        if (response.measurements() == null) {
            throw new GiosDataFormatException("GIOŚ data response has no measurement list");
        }
        return response.measurements();
    }

    private String singleSensorCode(List<GiosMeasurement> measurements) {
        SequencedSet<String> codes = new LinkedHashSet<>();
        for (GiosMeasurement measurement : measurements) {
            codes.add(measurement.sensorCode());
        }
        if (codes.size() != 1 || codes.contains(null)) {
            throw new GiosDataFormatException("GIOŚ data response must have exactly one sensor code, got " + codes);
        }
        return codes.getFirst();
    }

    private Set<Instant> duplicates(List<Instant> instants) {
        Map<Instant, Integer> counts = new HashMap<>();
        for (Instant instant : instants) {
            counts.merge(instant, 1, Integer::sum);
        }
        Set<Instant> duplicated = new TreeSet<>();
        counts.forEach((instant, count) -> {
            if (count > 1) {
                duplicated.add(instant);
            }
        });
        return duplicated;
    }

    static Instant toInstant(String date) {
        if (date == null) {
            throw new GiosDataFormatException("GIOŚ measurement has no date");
        }
        try {
            return LocalDateTime.parse(date, GIOS_DATE).atOffset(GIOS_OFFSET).toInstant();
        } catch (DateTimeParseException e) {
            throw new GiosDataFormatException("GIOŚ measurement date '" + date + "' is not yyyy-MM-dd HH:mm:ss", e);
        }
    }
}
