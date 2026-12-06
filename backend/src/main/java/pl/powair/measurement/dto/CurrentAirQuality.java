package pl.powair.measurement.dto;

import java.util.List;

public record CurrentAirQuality(Integer stationId, List<CurrentValue> pollutants) {

    public CurrentAirQuality {
        pollutants = List.copyOf(pollutants);
    }
}
