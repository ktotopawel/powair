package pl.powair.station.dto;

import pl.powair.station.Station;

public record StationSummary(
        Integer id,
        String code,
        String name,
        String city,
        String voivodeship,
        String street,
        boolean active
) {

    public static StationSummary from(Station station) {
        return new StationSummary(
                station.getId(),
                station.getCode(),
                station.getName(),
                station.getCity(),
                station.getVoivodeship(),
                station.getStreet(),
                station.isActive()
        );
    }
}
