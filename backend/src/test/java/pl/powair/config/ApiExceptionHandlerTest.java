package pl.powair.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pl.powair.station.StationController;
import pl.powair.station.StationNotFoundException;
import pl.powair.station.StationService;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StationController.class)
@Import(SecurityConfig.class)
class ApiExceptionHandlerTest {

    private static final String SECRET_MESSAGE = "relation \"stations\" does not exist at pl.powair.Internal";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StationService service;

    @Test
    void unexpectedErrorOnPublicEndpointIsInternalServerErrorNotUnauthorized() throws Exception {
        when(service.search(any(), any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenThrow(new IllegalStateException(SECRET_MESSAGE));

        mvc.perform(get("/api/stations"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.instance").value("/api/stations"));
    }

    @Test
    void unexpectedErrorHidesImplementationDetails() throws Exception {
        when(service.get(7)).thenThrow(new IllegalStateException(SECRET_MESSAGE));

        mvc.perform(get("/api/stations/7"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("does not exist"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(content().string(not(containsString("pl.powair"))))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());
    }

    @Test
    void unreachableDatabaseIsServiceUnavailable() throws Exception {
        when(service.voivodeships()).thenThrow(new DataAccessResourceFailureException(SECRET_MESSAGE));

        mvc.perform(get("/api/stations/voivodeships"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(content().string(not(containsString("does not exist"))));
    }

    @Test
    void stationNotFoundStaysNotFound() throws Exception {
        when(service.get(999)).thenThrow(new StationNotFoundException(999));

        mvc.perform(get("/api/stations/999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void validationErrorStaysBadRequest() throws Exception {
        mvc.perform(get("/api/stations?size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void typeMismatchStaysBadRequest() throws Exception {
        mvc.perform(get("/api/stations/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unknownPathUnderPublicPrefixIsNotFoundProblem() throws Exception {
        mvc.perform(get("/api/stations/7/history"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
