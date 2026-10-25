package pl.powair.gios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record GiosSensorListResponse(
        @JsonProperty("Lista stanowisk pomiarowych dla podanej stacji") List<GiosSensor> sensors,
        @JsonProperty("totalPages") int totalPages
) {
}
