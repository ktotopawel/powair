package pl.powair.gios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record GiosSensor(
        @JsonProperty("Identyfikator stanowiska") int id,
        @JsonProperty("Identyfikator stacji") int stationId,
        @JsonProperty("Wskaźnik") String pollutantName,
        @JsonProperty("Id wskaźnika") int pollutantId,
        @JsonProperty("Wskaźnik - kod") String pollutantCode
) {
}
