package pl.powair.gios.live;

import java.math.BigDecimal;
import java.time.Instant;

public record LiveRow(Instant measuredAt, BigDecimal value) {
}
