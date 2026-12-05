package pl.powair.station;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pl.powair.common.PageResponse;
import pl.powair.station.dto.PollutantInfo;
import pl.powair.station.dto.StationDetails;
import pl.powair.station.dto.StationSummary;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StationController.class)
@AutoConfigureMockMvc(addFilters = false)
class StationControllerTest {

    private static final StationSummary KOSSUTHA = new StationSummary(
            7, "SlKatoKossut", "Katowice, ul. Kossutha", "Katowice", "ŚLĄSKIE", "ul. Kossutha 6", true);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StationService service;

    @Test
    void listUsesDefaultsWhenNoParametersAreGiven() throws Exception {
        when(service.search(any(), any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get("/api/stations")).andExpect(status().isOk());

        verify(service).search(null, null, null, false, 0, 20);
    }

    @Test
    void listPassesFiltersAndPagingToTheService() throws Exception {
        when(service.search(any(), any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 2, 5, 0, 0));

        mvc.perform(get("/api/stations")
                        .param("q", "kossutha")
                        .param("city", "katowice")
                        .param("voivodeship", "ŚLĄSKIE")
                        .param("includeInactive", "true")
                        .param("page", "2")
                        .param("size", "5"))
                .andExpect(status().isOk());

        verify(service).search("kossutha", "katowice", "ŚLĄSKIE", true, 2, 5);
    }

    @Test
    void listReturnsOurPageShape() throws Exception {
        when(service.search(any(), any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(KOSSUTHA), 0, 20, 31, 2));

        mvc.perform(get("/api/stations"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[0].code").value("SlKatoKossut"))
                .andExpect(jsonPath("$.content[0].name").value("Katowice, ul. Kossutha"))
                .andExpect(jsonPath("$.content[0].city").value("Katowice"))
                .andExpect(jsonPath("$.content[0].voivodeship").value("ŚLĄSKIE"))
                .andExpect(jsonPath("$.content[0].street").value("ul. Kossutha 6"))
                .andExpect(jsonPath("$.content[0].active").value(true))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(31))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.pageable").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"size=0", "size=101", "page=-1", "page=abc", "size=abc", "includeInactive=maybe"})
    void invalidListParametersReturnBadRequestProblem(String query) throws Exception {
        mvc.perform(get("/api/stations?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.trace").doesNotExist());

        verifyNoInteractions(service);
    }

    @Test
    void boundaryPageSizesAreAccepted() throws Exception {
        when(service.search(any(), any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 1, 0, 0));

        mvc.perform(get("/api/stations?size=1")).andExpect(status().isOk());
        mvc.perform(get("/api/stations?size=100")).andExpect(status().isOk());
    }

    @Test
    void detailsReturnStationWithPollutants() throws Exception {
        when(service.get(7)).thenReturn(new StationDetails(
                7, "SlKatoKossut", "Katowice, ul. Kossutha", "Katowice", "ŚLĄSKIE", "ul. Kossutha 6",
                new BigDecimal("50.264611"), new BigDecimal("18.975028"), false,
                List.of(new PollutantInfo("NO2", "dwutlenek azotu", "µg/m3"),
                        new PollutantInfo("PM10", "pył zawieszony PM10", "µg/m3"))));

        mvc.perform(get("/api/stations/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.code").value("SlKatoKossut"))
                .andExpect(jsonPath("$.name").value("Katowice, ul. Kossutha"))
                .andExpect(jsonPath("$.city").value("Katowice"))
                .andExpect(jsonPath("$.voivodeship").value("ŚLĄSKIE"))
                .andExpect(jsonPath("$.street").value("ul. Kossutha 6"))
                .andExpect(jsonPath("$.latitude").value(50.264611))
                .andExpect(jsonPath("$.longitude").value(18.975028))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.pollutants.length()").value(2))
                .andExpect(jsonPath("$.pollutants[1].code").value("PM10"))
                .andExpect(jsonPath("$.pollutants[1].name").value("pył zawieszony PM10"))
                .andExpect(jsonPath("$.pollutants[1].unit").value("µg/m3"));
    }

    @Test
    void unknownStationReturnsNotFoundProblem() throws Exception {
        when(service.get(999)).thenThrow(new StationNotFoundException(999));

        mvc.perform(get("/api/stations/999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value(containsString("999")))
                .andExpect(jsonPath("$.instance").value("/api/stations/999"));
    }

    @Test
    void nonNumericIdReturnsBadRequestProblem() throws Exception {
        mvc.perform(get("/api/stations/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.trace").doesNotExist());

        verifyNoInteractions(service);
    }

    @Test
    void voivodeshipsAreAPlainArrayOfStrings() throws Exception {
        when(service.voivodeships()).thenReturn(List.of("DOLNOŚLĄSKIE", "ŁÓDZKIE", "ŚLĄSKIE"));

        mvc.perform(get("/api/stations/voivodeships"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0]").value("DOLNOŚLĄSKIE"))
                .andExpect(jsonPath("$[2]").value("ŚLĄSKIE"));
    }
}
