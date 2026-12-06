package pl.powair.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pl.powair.common.PageResponse;
import pl.powair.measurement.CurrentAirQualityController;
import pl.powair.measurement.CurrentAirQualityService;
import pl.powair.measurement.dto.CurrentAirQuality;
import pl.powair.station.StationController;
import pl.powair.station.StationService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({StationController.class, CurrentAirQualityController.class})
@Import(SecurityConfig.class)
class SecurityConfigTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StationService service;

    @MockitoBean
    private CurrentAirQualityService currentAirQuality;

    @Test
    void stationEndpointsArePublic() throws Exception {
        when(service.search(any(), any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(service.voivodeships()).thenReturn(List.of());

        mvc.perform(get("/api/stations")).andExpect(status().isOk());
        mvc.perform(get("/api/stations/voivodeships")).andExpect(status().isOk());
    }

    @Test
    void currentAirQualityIsPublic() throws Exception {
        when(currentAirQuality.forStation(128)).thenReturn(new CurrentAirQuality(128, List.of()));

        mvc.perform(get("/api/stations/128/current")).andExpect(status().isOk());
    }

    @Test
    void otherPathsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/alerts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/")).andExpect(status().isUnauthorized());
    }
}
