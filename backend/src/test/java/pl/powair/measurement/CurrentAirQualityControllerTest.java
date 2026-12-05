package pl.powair.measurement;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pl.powair.measurement.dto.CurrentAirQuality;
import pl.powair.measurement.dto.CurrentValue;
import pl.powair.station.StationNotFoundException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CurrentAirQualityController.class)
@AutoConfigureMockMvc(addFilters = false)
class CurrentAirQualityControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CurrentAirQualityService service;

    @Test
    void returnsValuesAndNullsForPollutantsWithoutData() throws Exception {
        when(service.forStation(128)).thenReturn(new CurrentAirQuality(128, List.of(
                new CurrentValue("BaP(PM10)", "benzo(a)piren w PM10", "ng/m3", null, null, null, null),
                new CurrentValue("NO", "tlenek azotu", "µg/m3", new BigDecimal("0.000"),
                        Instant.parse("2026-12-05T14:00:00Z"), "1g", "live_api"),
                new CurrentValue("PM10", "pył zawieszony PM10", "µg/m3", new BigDecimal("76.900"),
                        Instant.parse("2026-12-05T14:00:00Z"), "1g", "live_api"))));

        mvc.perform(get("/api/stations/128/current"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.stationId").value(128))
                .andExpect(jsonPath("$.pollutants.length()").value(3))
                .andExpect(jsonPath("$.pollutants[0].code").value("BaP(PM10)"))
                .andExpect(jsonPath("$.pollutants[0].unit").value("ng/m3"))
                .andExpect(jsonPath("$.pollutants[0].value").isEmpty())
                .andExpect(jsonPath("$.pollutants[0].measuredAt").isEmpty())
                .andExpect(jsonPath("$.pollutants[0].averaging").isEmpty())
                .andExpect(jsonPath("$.pollutants[0].source").isEmpty())
                .andExpect(jsonPath("$.pollutants[1].value").value(0))
                .andExpect(jsonPath("$.pollutants[2].code").value("PM10"))
                .andExpect(jsonPath("$.pollutants[2].name").value("pył zawieszony PM10"))
                .andExpect(jsonPath("$.pollutants[2].value").value(76.9))
                .andExpect(jsonPath("$.pollutants[2].measuredAt").value("2026-12-05T14:00:00Z"))
                .andExpect(jsonPath("$.pollutants[2].averaging").value("1g"))
                .andExpect(jsonPath("$.pollutants[2].source").value("live_api"));
    }

    @Test
    void nullFieldsAreSentAsJsonNull() throws Exception {
        when(service.forStation(1)).thenReturn(new CurrentAirQuality(1, List.of(
                new CurrentValue("As(PM10)", "arsen w PM10", "ng/m3", null, null, null, null))));

        mvc.perform(get("/api/stations/1/current"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"value\":null")))
                .andExpect(content().string(containsString("\"measuredAt\":null")));
    }

    @Test
    void unknownStationReturnsNotFoundProblem() throws Exception {
        when(service.forStation(999)).thenThrow(new StationNotFoundException(999));

        mvc.perform(get("/api/stations/999/current"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value(containsString("999")))
                .andExpect(jsonPath("$.instance").value("/api/stations/999/current"));
    }

    @Test
    void nonNumericIdReturnsBadRequestProblem() throws Exception {
        mvc.perform(get("/api/stations/abc/current"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.trace").doesNotExist());

        verifyNoInteractions(service);
    }
}
