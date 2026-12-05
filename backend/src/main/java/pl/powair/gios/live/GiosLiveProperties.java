package pl.powair.gios.live;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("powair.gios.live")
public record GiosLiveProperties(
        boolean enabled,
        boolean runOnStartup,
        boolean reprocessOnStartup
) {
}
