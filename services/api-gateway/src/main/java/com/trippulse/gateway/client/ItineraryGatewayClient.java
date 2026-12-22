package com.trippulse.gateway.client;

import com.trippulse.gateway.config.CorrelationIdFilter;
import com.trippulse.gateway.dto.DownstreamDtos;
import com.trippulse.gateway.dto.SpotStoryResponse;
import com.trippulse.gateway.service.ResourceNotFoundException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class ItineraryGatewayClient {

    private final RestClient itineraryRestClient;

    public ItineraryGatewayClient(RestClient itineraryRestClient) {
        this.itineraryRestClient = itineraryRestClient;
    }

    @CircuitBreaker(name = "itineraryService")
    @Retry(name = "itineraryService")
    public DownstreamDtos.ItineraryServiceResponse compose(
            DownstreamDtos.ComposeItineraryRequest request,
            String correlationId
    ) {
        return itineraryRestClient.post()
                .uri("/api/v1/itineraries/compose")
                .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(DownstreamDtos.ItineraryServiceResponse.class);
    }

    @CircuitBreaker(name = "itineraryService")
    @Retry(name = "itineraryService")
    public DownstreamDtos.ItineraryServiceResponse save(
            DownstreamDtos.SaveItineraryRequest request,
            String correlationId
    ) {
        return itineraryRestClient.post()
                .uri("/api/v1/itineraries/save")
                .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(DownstreamDtos.ItineraryServiceResponse.class);
    }

    @CircuitBreaker(name = "itineraryService")
    @Retry(name = "itineraryService")
    public DownstreamDtos.ItineraryServiceResponse getById(UUID tripId, String correlationId) {
        try {
            return itineraryRestClient.get()
                    .uri("/api/v1/itineraries/{tripId}", tripId)
                    .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                    .retrieve()
                    .body(DownstreamDtos.ItineraryServiceResponse.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Trip not found for tripId: " + tripId);
        }
    }

    @CircuitBreaker(name = "itineraryService")
    @Retry(name = "itineraryService")
    public DownstreamDtos.ItineraryServiceResponse getByShortCode(String shortCode, String correlationId) {
        try {
            return itineraryRestClient.get()
                    .uri("/api/v1/itineraries/code/{shortCode}", shortCode)
                    .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                    .retrieve()
                    .body(DownstreamDtos.ItineraryServiceResponse.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Trip not found for code: " + shortCode);
        }
    }

    @CircuitBreaker(name = "itineraryService")
    @Retry(name = "itineraryService")
    public void deleteById(UUID tripId, String correlationId) {
        try {
            itineraryRestClient.delete()
                    .uri("/api/v1/itineraries/{tripId}", tripId)
                    .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Trip not found for tripId: " + tripId);
        }
    }

    @CircuitBreaker(name = "itineraryService")
    @Retry(name = "itineraryService")
    public SpotStoryResponse generateSpotStory(
            DownstreamDtos.SpotStoryRequest request,
            String correlationId
    ) {
        return itineraryRestClient.post()
                .uri("/api/v1/itineraries/spot-story")
                .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(SpotStoryResponse.class);
    }
}
