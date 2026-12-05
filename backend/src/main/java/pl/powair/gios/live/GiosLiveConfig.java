package pl.powair.gios.live;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(GiosLiveProperties.class)
public class GiosLiveConfig {
}
