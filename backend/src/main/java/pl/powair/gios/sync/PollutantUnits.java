package pl.powair.gios.sync;

import java.util.Set;

public final class PollutantUnits {

    public static final String MICROGRAMS = "µg/m3";
    public static final String NANOGRAMS = "ng/m3";

    private static final Set<String> NANOGRAM_CODES = Set.of(
            "As(PM10)",
            "Cd(PM10)",
            "Ni(PM10)",
            "BaP(PM10)",
            "BaA(PM10)",
            "BbF(PM10)",
            "BjF(PM10)",
            "BkF(PM10)",
            "DBahA(PM10)",
            "IP(PM10)",
            "Hg(TGM)");

    private PollutantUnits() {
    }

    public static String unitFor(String pollutantCode) {
        return NANOGRAM_CODES.contains(pollutantCode) ? NANOGRAMS : MICROGRAMS;
    }
}
