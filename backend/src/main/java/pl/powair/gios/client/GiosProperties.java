package pl.powair.gios.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("powair.gios")
public record GiosProperties(
        URI baseUrl,
        Duration metadataMinInterval,
        Duration dataMinInterval,
        Duration connectTimeout,
        Duration readTimeout
) {
}
