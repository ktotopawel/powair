package pl.powair.gios.sync;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PollutantUnitsTest {

    @ParameterizedTest
    @ValueSource(strings = {"As(PM10)", "Cd(PM10)", "Ni(PM10)", "BaP(PM10)", "BaA(PM10)", "BbF(PM10)",
            "BjF(PM10)", "BkF(PM10)", "DBahA(PM10)", "IP(PM10)", "Hg(TGM)"})
    void heavyMetalsAndPahsAreInNanograms(String code) {
        assertThat(PollutantUnits.unitFor(code)).isEqualTo("ng/m3");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PM10", "PM2.5", "NO2", "NO", "NOx", "SO2", "O3", "CO", "C6H6", "Pb(PM10)"})
    void everythingElseIsInMicrograms(String code) {
        assertThat(PollutantUnits.unitFor(code)).isEqualTo("µg/m3");
    }
}
