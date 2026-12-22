package com.trippulse.mobility.client;

import com.trippulse.mobility.client.TransitousDtos.TransitousPlanResponse;
import com.trippulse.mobility.client.TransitousDtos.TransitousStop;
import com.trippulse.mobility.dto.TransitFilter;
import com.trippulse.mobility.dto.TravelMode;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class TransitousClient {

    private static final String REGIONAL_TRANSIT_MODES =
            "REGIONAL_FAST_RAIL,REGIONAL_RAIL,SUBURBAN,SUBWAY,TRAM,BUS,FERRY";

    private static final ParameterizedTypeReference<List<TransitousStop>> STOP_LIST_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient transitousRestClient;

    public TransitousClient(RestClient transitousRestClient) {
        this.transitousRestClient = transitousRestClient;
    }

    @CircuitBreaker(name = "transitous")
    @Retry(name = "transitous")
    public List<TransitousStop> geocode(String text) {
        List<TransitousStop> stops = transitousRestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/geocode")
                        .queryParam("text", text)
                        .build())
                .retrieve()
                .body(STOP_LIST_TYPE);
        return stops == null ? List.of() : stops;
    }

    @CircuitBreaker(name = "transitous")
    @Retry(name = "transitous")
    public TransitousPlanResponse plan(
            String fromPlace,
            String toPlace,
            String utcTime,
            TravelMode travelMode,
            TransitFilter transitFilter
    ) {
        // Never send requireBikeTransport=true: regional DELFI GTFS feeds omit bikes_allowed and return 0 results.
        TransitousPlanResponse response = transitousRestClient.get()
                .uri(uriBuilder -> {
                    uriBuilder.path("/api/v1/plan")
                            .queryParam("fromPlace", fromPlace)
                            .queryParam("toPlace", toPlace)
                            .queryParam("time", utcTime)
                            .queryParam("numItineraries", 2);
                    if (transitFilter == null || transitFilter == TransitFilter.REGIONAL_ONLY) {
                        uriBuilder.queryParam("transitModes", REGIONAL_TRANSIT_MODES);
                    }
                    if (travelMode == TravelMode.BIKE_TRANSIT) {
                        uriBuilder.queryParam("preTransitModes", "BIKE")
                                .queryParam("postTransitModes", "BIKE");
                    } else if (travelMode == TravelMode.CAR_TRANSIT) {
                        uriBuilder.queryParam("preTransitModes", "CAR")
                                .queryParam("postTransitModes", "CAR");
                    }
                    return uriBuilder.build();
                })
                .retrieve()
                .body(TransitousPlanResponse.class);
        return response == null ? new TransitousPlanResponse(List.of()) : response;
    }
}
