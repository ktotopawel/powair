package pl.powair.gios.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record GiosErrorResponse(
        @JsonProperty("error_code") String errorCode
) {
}
