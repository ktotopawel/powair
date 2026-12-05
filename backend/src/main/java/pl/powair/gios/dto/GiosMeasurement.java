package pl.powair.gios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record GiosMeasurement(
        @JsonProperty("Kod stanowiska") String sensorCode,
        @JsonProperty("Data") String date,
        @JsonProperty("Wartość") BigDecimal value
) {
}
