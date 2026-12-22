package com.trippulse.gateway.client;

import com.trippulse.gateway.config.CorrelationIdFilter;
import com.trippulse.gateway.dto.DownstreamDtos;
import com.trippulse.gateway.dto.TravelMode;
import com.trippulse.gateway.service.ResourceNotFoundException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

@Component
public class ContextGatewayClient {

    private final RestClient contextRestClient;

    public ContextGatewayClient(RestClient contextRestClient) {
        this.contextRestClient = contextRestClient;
    }

    @CircuitBreaker(name = "contextService")
    @Retry(name = "contextService")
    public DownstreamDtos.ContextEnrichmentResponse getEnrichment(
            String destination,
            LocalDate date,
            TravelMode travelMode,
            String targetLang,
            Double lat,
            Double lon,
            String countryCode,
            String timezone,
            String correlationId
    ) {
        try {
            return contextRestClient.get()
                    .uri(uriBuilder -> {
                        var b = uriBuilder
                                .path("/api/v1/context/enrichment")
                                .queryParam("destination", destination)
                                .queryParam("date", date.toString())
                                .queryParam("travelMode", travelMode.name())
                                .queryParam("targetLang", targetLang);
                        if (lat != null && lon != null) {
                            b.queryParam("lat", lat).queryParam("lon", lon);
                            if (countryCode != null && !countryCode.isBlank()) {
                                b.queryParam("countryCode", countryCode);
                            }
                            if (timezone != null && !timezone.isBlank()) {
                                b.queryParam("timezone", timezone);
                            }
                        }
                        return b.build();
                    })
                    .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                    .retrieve()
                    .body(DownstreamDtos.ContextEnrichmentResponse.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Destination context not found: " + destination);
        }
    }

    @CircuitBreaker(name = "contextService")
    @Retry(name = "contextService")
    public DownstreamDtos.SpotContextResponse getSpotContext(
            long pageId,
            String wikiLang,
            String targetLang,
            String correlationId
    ) {
        try {
            return contextRestClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/v1/context/spots/{pageId}")
                            .queryParam("wikiLang", wikiLang)
                            .queryParam("targetLang", targetLang)
                            .build(pageId))
                    .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                    .retrieve()
                    .body(DownstreamDtos.SpotContextResponse.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Spot not found for pageId=" + pageId + " (" + wikiLang + ")");
        }
    }
}
