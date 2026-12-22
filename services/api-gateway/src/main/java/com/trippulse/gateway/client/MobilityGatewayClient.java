package com.trippulse.gateway.client;

import com.trippulse.gateway.config.CorrelationIdFilter;
import com.trippulse.gateway.dto.DownstreamDtos;
import com.trippulse.gateway.dto.StationSearchResponse;
import com.trippulse.gateway.dto.TransitFilter;
import com.trippulse.gateway.dto.TravelMode;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

@Component
public class MobilityGatewayClient {

    private final RestClient mobilityRestClient;

    public MobilityGatewayClient(RestClient mobilityRestClient) {
        this.mobilityRestClient = mobilityRestClient;
    }

    @CircuitBreaker(name = "mobilityService")
    @Retry(name = "mobilityService")
    public StationSearchResponse searchStations(String query, int limit, String correlationId) {
        return mobilityRestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/mobility/stations")
                        .queryParam("query", query)
                        .queryParam("limit", limit)
                        .build())
                .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                .retrieve()
                .body(StationSearchResponse.class);
    }

    @CircuitBreaker(name = "mobilityService")
    @Retry(name = "mobilityService")
    public DownstreamDtos.MobilityJourneyResponse getJourneys(
            String origin,
            String destination,
            LocalDate date,
            String departureTime,
            String returnTime,
            TravelMode travelMode,
            TransitFilter transitFilter,
            Double originLat,
            Double originLon,
            Double destinationLat,
            Double destinationLon,
            String correlationId
    ) {
        TransitFilter effectiveFilter = transitFilter != null ? transitFilter : TransitFilter.REGIONAL_ONLY;
        return mobilityRestClient.get()
                .uri(uriBuilder -> {
                    var b = uriBuilder
                            .path("/api/v1/mobility/journeys")
                            .queryParam("origin", origin)
                            .queryParam("destination", destination)
                            .queryParam("date", date.toString())
                            .queryParam("departureTime", departureTime)
                            .queryParam("travelMode", travelMode.name())
                            .queryParam("transitFilter", effectiveFilter.name());
                    if (returnTime != null && !returnTime.isBlank()) {
                        b.queryParam("returnTime", returnTime);
                    }
                    if (originLat != null && originLon != null) {
                        b.queryParam("originLat", originLat).queryParam("originLon", originLon);
                    }
                    if (destinationLat != null && destinationLon != null) {
                        b.queryParam("destinationLat", destinationLat).queryParam("destinationLon", destinationLon);
                    }
                    return b.build();
                })
                .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                .retrieve()
                .body(DownstreamDtos.MobilityJourneyResponse.class);
    }
}
