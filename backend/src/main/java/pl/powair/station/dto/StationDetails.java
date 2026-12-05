package pl.powair.station.dto;

import pl.powair.station.Station;

import java.math.BigDecimal;
import java.util.List;

public record StationDetails(
        Integer id,
        String code,
        String name,
        String city,
        String voivodeship,
        String street,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean active,
        List<PollutantInfo> pollutants
) {

    public static StationDetails from(Station station, List<PollutantInfo> pollutants) {
        return new StationDetails(
                station.getId(),
                station.getCode(),
                station.getName(),
                station.getCity(),
                station.getVoivodeship(),
                station.getStreet(),
                station.getLatitude(),
                station.getLongitude(),
                station.isActive(),
                List.copyOf(pollutants)
        );
    }
}
