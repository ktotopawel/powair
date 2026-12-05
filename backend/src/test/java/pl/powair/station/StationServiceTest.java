package pl.powair.station;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import pl.powair.common.PageResponse;
import pl.powair.station.dto.StationDetails;
import pl.powair.station.dto.StationSummary;
import pl.powair.station.repository.PollutantRepository;
import pl.powair.station.repository.StationRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StationServiceTest {

    @Mock
    private StationRepository stations;

    @Mock
    private PollutantRepository pollutants;

    @InjectMocks
    private StationService service;

    @Test
    void blankFiltersBecomeNullAndOthersAreTrimmed() {
        when(stations.search(any(), any(), any(), anyBoolean(), any())).thenReturn(Page.empty());

        service.search("  ", "  Kraków ", "", true, 1, 10);

        verify(stations).search(null, "Kraków", null, true, PageRequest.of(1, 10));
    }

    @Test
    void searchMapsThePageToOurShape() {
        Station station = station(3, "Kraków, ul. Bujaka", true);
        when(stations.search(any(), any(), any(), anyBoolean(), any()))
                .thenReturn(new PageImpl<>(List.of(station), PageRequest.of(1, 1), 3));

        PageResponse<StationSummary> page = service.search(null, null, null, false, 1, 1);

        assertThat(page.content()).extracting(StationSummary::name).containsExactly("Kraków, ul. Bujaka");
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(1);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(3);
    }

    @Test
    void getReturnsStationWithItsPollutants() {
        Pollutant pm10 = new Pollutant();
        ReflectionTestUtils.setField(pm10, "code", "PM10");
        ReflectionTestUtils.setField(pm10, "name", "pył zawieszony PM10");
        ReflectionTestUtils.setField(pm10, "unit", "µg/m3");
        when(stations.findById(5)).thenReturn(Optional.of(station(5, "Katowice, ul. Wrocławska", false)));
        when(pollutants.findMeasuredAtStation(5)).thenReturn(List.of(pm10));

        StationDetails details = service.get(5);

        assertThat(details.id()).isEqualTo(5);
        assertThat(details.active()).isFalse();
        assertThat(details.latitude()).isEqualByComparingTo("50.1");
        assertThat(details.pollutants()).singleElement()
                .satisfies(p -> assertThat(p.unit()).isEqualTo("µg/m3"));
    }

    @Test
    void getThrowsNotFoundForUnknownId() {
        when(stations.findById(42)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(42))
                .isInstanceOf(StationNotFoundException.class)
                .hasMessageContaining("42");
    }

    private static Station station(Integer id, String name, boolean active) {
        Station station = new Station();
        ReflectionTestUtils.setField(station, "id", id);
        ReflectionTestUtils.setField(station, "name", name);
        ReflectionTestUtils.setField(station, "latitude", new BigDecimal("50.1"));
        ReflectionTestUtils.setField(station, "active", active);
        return station;
    }
}
