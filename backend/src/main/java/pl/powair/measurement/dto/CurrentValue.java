package pl.powair.measurement.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CurrentValue(
        String code,
        String name,
        String unit,
        BigDecimal value,
        Instant measuredAt,
        String averaging,
        String source
) {
}
