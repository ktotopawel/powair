package pl.powair.station.dto;

import pl.powair.station.Pollutant;

public record PollutantInfo(String code, String name, String unit) {

    public static PollutantInfo from(Pollutant pollutant) {
        return new PollutantInfo(pollutant.getCode(), pollutant.getName(), pollutant.getUnit());
    }
}
