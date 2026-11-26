package com.qaryati.geography;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GeocodingProperties.class)
public class GeocodingConfig {

    @Bean
    GeocodingProvider nominatimGeocodingProvider(GeocodingProperties properties) {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(properties.connectTimeout());
        requests.setReadTimeout(properties.readTimeout());
        MinIntervalRateLimiter limiter = new MinIntervalRateLimiter(properties.minInterval(),
                properties.maxQueueWait(), System::nanoTime, Sleeper.THREAD);
        return new NominatimGeocodingProvider(RestClient.builder().requestFactory(requests), properties,
                limiter, Sleeper.THREAD);
    }
}
