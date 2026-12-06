package pl.powair.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import pl.powair.TestcontainersConfiguration;

import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void specListsStationEndpointsWithTheirParameters() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/stations'].get").exists())
                .andExpect(jsonPath("$.paths['/api/stations/{id}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/stations/voivodeships'].get").exists())
                .andExpect(jsonPath("$.paths['/api/stations/{id}/current'].get").exists())
                .andExpect(jsonPath("$.paths['/api/stations'].get.parameters[*].name")
                        .value(hasItems("page", "size", "q", "city", "voivodeship", "includeInactive")))
                .andExpect(jsonPath("$.paths['/api/stations'].get.parameters[?(@.name == 'size')].schema.maximum")
                        .value(hasItems(100)));
    }

    @Test
    void swaggerUiIsPublic() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
