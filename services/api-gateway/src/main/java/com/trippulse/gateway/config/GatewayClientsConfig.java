package com.trippulse.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class GatewayClientsConfig {

    @Bean
    public RestClient mobilityRestClient(
            RestClient.Builder builder,
            @Value("${trippulse.gateway.mobility-service-url:http://localhost:8081}") String baseUrl,
            @Value("${trippulse.gateway.connect-timeout-ms:4000}") int connectTimeoutMs,
            @Value("${trippulse.gateway.read-timeout-ms:15000}") int readTimeoutMs
    ) {
        return buildClient(builder, baseUrl, connectTimeoutMs, readTimeoutMs);
    }

    @Bean
    public RestClient contextRestClient(
            RestClient.Builder builder,
            @Value("${trippulse.gateway.context-service-url:http://localhost:8082}") String baseUrl,
            @Value("${trippulse.gateway.connect-timeout-ms:4000}") int connectTimeoutMs,
            @Value("${trippulse.gateway.read-timeout-ms:15000}") int readTimeoutMs
    ) {
        return buildClient(builder, baseUrl, connectTimeoutMs, readTimeoutMs);
    }

    @Bean
    public RestClient itineraryRestClient(
            RestClient.Builder builder,
            @Value("${trippulse.gateway.itinerary-service-url:http://localhost:8083}") String baseUrl,
            @Value("${trippulse.gateway.connect-timeout-ms:4000}") int connectTimeoutMs,
            @Value("${trippulse.gateway.read-timeout-ms:15000}") int readTimeoutMs
    ) {
        return buildClient(builder, baseUrl, connectTimeoutMs, readTimeoutMs);
    }

    private RestClient buildClient(RestClient.Builder builder, String baseUrl, int connectMs, int readMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectMs);
        factory.setReadTimeout(readMs);
        return builder.clone()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }
}
