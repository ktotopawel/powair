package pl.powair.gios.sync;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("powair.gios.sync")
public record GiosSyncProperties(
        boolean runOnStartup,
        String voivodeship
) {

    public boolean hasVoivodeshipFilter() {
        return voivodeship != null && !voivodeship.isBlank();
    }
}
