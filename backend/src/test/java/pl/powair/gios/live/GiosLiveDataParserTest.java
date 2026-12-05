package pl.powair.gios.live;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GiosLiveDataParserTest {

    private final GiosLiveDataParser parser = new GiosLiveDataParser(JsonMapper.builder().build());

    @Test
    void parsesRealResponse() throws IOException {
        LiveData data = parser.parse(fixture("data-getData-5376.json"));

        assertThat(data.sensorCode()).isEqualTo("SlKatoKossut-PM10-1g");
        assertThat(data.rows()).hasSize(63);
        assertThat(data.rows().getFirst().measuredAt()).isEqualTo(Instant.parse("2026-10-25T13:00:00Z"));
        assertThat(data.rows().getFirst().value()).isEqualByComparingTo("6.7");
        assertThat(data.rows().getLast().measuredAt()).isEqualTo(Instant.parse("2026-10-22T23:00:00Z"));
    }

    @Test
    void keepsBothAutumnDstNightHoursOfRealResponse() throws IOException {
        LiveData data = parser.parse(fixture("data-getData-5376.json"));

        assertThat(data.rows()).extracting(LiveRow::measuredAt)
                .contains(Instant.parse("2026-10-25T01:00:00Z"), Instant.parse("2026-10-25T02:00:00Z"))
                .doesNotHaveDuplicates();
    }

    @Test
    void givesSameResultAfterRoundTripThroughMongoBson() throws IOException {
        String original = fixture("data-getData-5376.json");
        String throughBson = org.bson.Document.parse(original).toJson();

        LiveData direct = parser.parse(original);
        LiveData fromMongo = parser.parse(throughBson);

        assertThat(fromMongo).isEqualTo(direct);
        assertThat(fromMongo.rows()).extracting(row -> row.value().toPlainString())
                .containsExactlyElementsOf(direct.rows().stream().map(row -> row.value().toPlainString()).toList());
    }

    @Test
    void usesFixedOffsetInWinter() {
        assertThat(GiosLiveDataParser.toInstant("2026-01-15 14:00:00")).isEqualTo(Instant.parse("2026-01-15T13:00:00Z"));
    }

    @Test
    void usesFixedOffsetInSummer() throws IOException {
        LiveData data = parser.parse(fixture("data-getData-handmade-summer.json"));

        assertThat(data.rows()).extracting(LiveRow::measuredAt)
                .containsExactly(Instant.parse("2026-07-15T13:00:00Z"), Instant.parse("2026-07-15T12:00:00Z"));
    }

    @Test
    void skipsNullValues() throws IOException {
        LiveData data = parser.parse(fixture("data-getData-handmade-null.json"));

        assertThat(data.rows()).extracting(LiveRow::measuredAt)
                .containsExactly(Instant.parse("2026-11-20T11:00:00Z"), Instant.parse("2026-11-20T09:00:00Z"));
    }

    @Test
    void dropsBothRowsOfDuplicatedLabel() throws IOException {
        LiveData data = parser.parse(fixture("data-getData-handmade-duplicate-label.json"));

        assertThat(data.rows()).extracting(LiveRow::measuredAt)
                .containsExactly(Instant.parse("2026-03-29T03:00:00Z"), Instant.parse("2026-03-29T00:00:00Z"));
    }

    @Test
    void dropsDuplicatedLabelEvenWhenOneOfThemIsNull() {
        String body = """
                {"Lista danych pomiarowych":[
                  {"Kod stanowiska":"X-PM10-1g","Data":"2026-03-29 03:00:00","Wartość":null},
                  {"Kod stanowiska":"X-PM10-1g","Data":"2026-03-29 03:00:00","Wartość":20.0},
                  {"Kod stanowiska":"X-PM10-1g","Data":"2026-03-29 01:00:00","Wartość":20.4}]}
                """;

        assertThat(parser.parse(body).rows()).extracting(LiveRow::measuredAt)
                .containsExactly(Instant.parse("2026-03-29T00:00:00Z"));
    }

    @Test
    void returnsNoCodeForEmptyList() throws IOException {
        LiveData data = parser.parse(fixture("data-getData-handmade-empty.json"));

        assertThat(data.sensorCode()).isNull();
        assertThat(data.rows()).isEmpty();
    }

    @Test
    void returnsCodeWhenAllValuesAreNull() {
        String body = """
                {"Lista danych pomiarowych":[{"Kod stanowiska":"X-CO-1g","Data":"2026-11-20 12:00:00","Wartość":null}]}
                """;

        LiveData data = parser.parse(body);

        assertThat(data.sensorCode()).isEqualTo("X-CO-1g");
        assertThat(data.rows()).isEmpty();
    }

    @Test
    void rejectsTwoSensorCodes() throws IOException {
        String body = fixture("data-getData-handmade-mixed-codes.json");

        assertThatThrownBy(() -> parser.parse(body))
                .isInstanceOf(GiosDataFormatException.class)
                .hasMessageContaining("SlKatoKossut-PM25-1g");
    }

    @Test
    void rejectsMalformedDate() throws IOException {
        String body = fixture("data-getData-handmade-bad-date.json");

        assertThatThrownBy(() -> parser.parse(body))
                .isInstanceOf(GiosDataFormatException.class)
                .hasMessageContaining("2026-11-20T11:00");
    }

    @Test
    void rejectsInvalidJson() {
        assertThatThrownBy(() -> parser.parse("<html>Bad gateway</html>"))
                .isInstanceOf(GiosDataFormatException.class);
    }

    @Test
    void rejectsResponseWithoutMeasurementList() throws IOException {
        String body = fixture("data-getData-5377-manual-error.json");

        assertThatThrownBy(() -> parser.parse(body))
                .isInstanceOf(GiosDataFormatException.class);
    }

    private String fixture(String file) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/gios/" + file)) {
            assertThat(in).as("test resource /gios/%s", file).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
