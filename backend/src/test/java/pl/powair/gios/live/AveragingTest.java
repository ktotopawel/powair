package pl.powair.gios.live;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class AveragingTest {

    @Test
    void readsHourlySuffix() {
        assertThat(Averaging.fromSensorCode("SlKatoKossut-PM10-1g")).isEqualTo(Averaging.HOURLY);
    }

    @Test
    void readsDailySuffix() {
        assertThat(Averaging.fromSensorCode("SlKatoKossut-PM10-24g")).isEqualTo(Averaging.DAILY);
    }

    @Test
    void usesLastDashForIndicatorsWithDashOrBrackets() {
        assertThat(Averaging.fromSensorCode("SlKatoKossut-BaP(PM10)-24g")).isEqualTo(Averaging.DAILY);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"SlKatoKossut-PM10-8g", "SlKatoKossut", "SlKatoKossut-PM10-", "SlKatoKossut-PM10-1G"})
    void returnsNullForUnknownSuffix(String code) {
        assertThat(Averaging.fromSensorCode(code)).isNull();
    }

    @Test
    void exposesDatabaseValue() {
        assertThat(Averaging.HOURLY.dbValue()).isEqualTo("1g");
        assertThat(Averaging.DAILY.dbValue()).isEqualTo("24g");
    }
}
