package pl.powair.station;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.powair.common.PageResponse;
import pl.powair.station.dto.StationDetails;
import pl.powair.station.dto.StationSummary;

import java.util.List;

@RestController
@RequestMapping("/api/stations")
@RequiredArgsConstructor
public class StationController {

    private final StationService service;

    @GetMapping
    public PageResponse<StationSummary> list(
            @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String voivodeship,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return service.search(q, city, voivodeship, includeInactive, page, size);
    }

    @GetMapping("/{id}")
    public StationDetails get(@PathVariable Integer id) {
        return service.get(id);
    }

    @GetMapping("/voivodeships")
    public List<String> voivodeships() {
        return service.voivodeships();
    }
}
