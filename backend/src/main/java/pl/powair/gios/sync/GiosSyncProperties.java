package pl.powair.gios.sync;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("powair.gios.sync")
public record GiosSyncProperties(
        boolean runOnStartup,
        String voivodeship
) {

    public GiosSyncProperties {
        voivodeship = voivodeship == null ? null : voivodeship.strip();
    }

    public boolean hasVoivodeshipFilter() {
        return voivodeship != null && !voivodeship.isEmpty();
    }
}
