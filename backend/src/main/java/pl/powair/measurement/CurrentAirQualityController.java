package pl.powair.measurement;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import pl.powair.measurement.dto.CurrentAirQuality;

@RestController
@RequiredArgsConstructor
public class CurrentAirQualityController {

    private final CurrentAirQualityService service;

    @GetMapping("/api/stations/{id}/current")
    public CurrentAirQuality current(@PathVariable Integer id) {
        return service.forStation(id);
    }
}
