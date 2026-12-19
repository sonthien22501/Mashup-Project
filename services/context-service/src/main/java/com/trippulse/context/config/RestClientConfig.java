package com.trippulse.context.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    public RestClient contextRestClient(
            @Value("${trippulse.context.connect-timeout-ms:4000}") int connectTimeoutMs,
            @Value("${trippulse.context.read-timeout-ms:8000}") int readTimeoutMs,
            @Value("${trippulse.context.user-agent:TripPulse/1.0 (https://github.com/sonthien22501/Mashup-Project; academic-student-project)}") String userAgent) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return RestClient.builder()
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();
    }

    @Bean
    public RestClient overpassRestClient(
            @Value("${trippulse.context.overpass.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${trippulse.context.overpass.read-timeout-ms:4000}") int readTimeoutMs,
            @Value("${trippulse.context.user-agent:TripPulse/1.0 (https://github.com/sonthien22501/Mashup-Project; academic-student-project)}") String userAgent) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return RestClient.builder()
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();
    }
}
