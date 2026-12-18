package com.trippulse.mobility.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class WebClientConfig {

    @Bean
    public RestClient transitousRestClient(
            @Value("${trippulse.mobility.base-url:https://api.transitous.org}") String baseUrl,
            @Value("${trippulse.mobility.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${trippulse.mobility.read-timeout-ms:10000}") int readTimeoutMs,
            @Value("${trippulse.mobility.user-agent:TripPulse/1.0}") String userAgent) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();
    }
}
