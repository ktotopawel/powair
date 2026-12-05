package pl.powair.measurement;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.powair.measurement.dto.CurrentAirQuality;
import pl.powair.station.StationNotFoundException;
import pl.powair.station.repository.StationRepository;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CurrentAirQualityService {

    private final StationRepository stations;
    private final CurrentValueRepository currentValues;

    public CurrentAirQuality forStation(Integer stationId) {
        if (!stations.existsById(stationId)) {
            throw new StationNotFoundException(stationId);
        }
        return new CurrentAirQuality(stationId, currentValues.findLatestPerPollutant(stationId));
    }
}
