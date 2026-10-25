package pl.powair.gios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record GiosStationListResponse(
        @JsonProperty("Lista stacji pomiarowych") List<GiosStation> stations,
        @JsonProperty("totalPages") int totalPages
) {
}
