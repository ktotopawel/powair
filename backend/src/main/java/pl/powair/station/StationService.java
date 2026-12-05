package pl.powair.station;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.powair.common.PageResponse;
import pl.powair.station.dto.PollutantInfo;
import pl.powair.station.dto.StationDetails;
import pl.powair.station.dto.StationSummary;
import pl.powair.station.repository.PollutantRepository;
import pl.powair.station.repository.StationRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StationService {

    private final StationRepository stations;
    private final PollutantRepository pollutants;

    public PageResponse<StationSummary> search(String q, String city, String voivodeship, boolean includeInactive,
                                               int page, int size) {
        var result = stations.search(blankToNull(q), blankToNull(city), blankToNull(voivodeship), includeInactive,
                PageRequest.of(page, size));
        return PageResponse.from(result.map(StationSummary::from));
    }

    public StationDetails get(Integer id) {
        Station station = stations.findById(id).orElseThrow(() -> new StationNotFoundException(id));
        List<PollutantInfo> measured = pollutants.findMeasuredAtStation(id).stream()
                .map(PollutantInfo::from)
                .toList();
        return StationDetails.from(station, measured);
    }

    public List<String> voivodeships() {
        return stations.findActiveVoivodeships();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }
}
