package pl.powair.gios.client;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Clock;

@Configuration
@EnableConfigurationProperties(GiosProperties.class)
public class GiosClientConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    GiosClient giosClient(GiosProperties properties, Clock clock) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());

        RestClient restClient = RestClient.builder()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(requestFactory)
                .build();
        GiosRateLimiter metadataRateLimiter =
                GiosRateLimiter.system(properties.metadataMinInterval());
        GiosRateLimiter dataRateLimiter =
                GiosRateLimiter.system(properties.dataMinInterval());

        return new GiosClient(restClient, metadataRateLimiter, dataRateLimiter, clock);
    }
}
