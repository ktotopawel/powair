package pl.powair.measurement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pl.powair.measurement.dto.CurrentAirQuality;
import pl.powair.measurement.dto.CurrentValue;
import pl.powair.station.StationNotFoundException;
import pl.powair.station.repository.StationRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentAirQualityServiceTest {

    @Mock
    private StationRepository stations;

    @Mock
    private CurrentValueRepository currentValues;

    @InjectMocks
    private CurrentAirQualityService service;

    @Test
    void returnsTheValuesOfAnExistingStation() {
        CurrentValue bap = new CurrentValue("BaP(PM10)", "benzo(a)piren w PM10", "ng/m3", null, null, null, null);
        when(stations.existsById(128)).thenReturn(true);
        when(currentValues.findLatestPerPollutant(128)).thenReturn(List.of(bap));

        CurrentAirQuality result = service.forStation(128);

        assertThat(result.stationId()).isEqualTo(128);
        assertThat(result.pollutants()).containsExactly(bap);
    }

    @Test
    void existingStationWithoutSensorsGivesAnEmptyList() {
        when(stations.existsById(5)).thenReturn(true);
        when(currentValues.findLatestPerPollutant(5)).thenReturn(List.of());

        assertThat(service.forStation(5).pollutants()).isEmpty();
    }

    @Test
    void unknownStationThrowsNotFound() {
        when(stations.existsById(42)).thenReturn(false);

        assertThatThrownBy(() -> service.forStation(42))
                .isInstanceOf(StationNotFoundException.class)
                .hasMessageContaining("42");
        verify(currentValues, never()).findLatestPerPollutant(anyInt());
    }
}
