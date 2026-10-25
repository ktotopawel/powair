package pl.powair.gios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record GiosStation(
        @JsonProperty("Identyfikator stacji") int id,
        @JsonProperty("Kod stacji") String code,
        @JsonProperty("Nazwa stacji") String name,
        @JsonProperty("WGS84 φ N") BigDecimal latitude,
        @JsonProperty("WGS84 λ E") BigDecimal longitude,
        @JsonProperty("Nazwa miasta") String city,
        @JsonProperty("Województwo") String voivodeship,
        @JsonProperty("Ulica") String street
) {
}
