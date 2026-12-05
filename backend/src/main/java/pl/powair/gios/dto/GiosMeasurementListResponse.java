package pl.powair.gios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record GiosMeasurementListResponse(
        @JsonProperty("Lista danych pomiarowych") List<GiosMeasurement> measurements
) {
}
