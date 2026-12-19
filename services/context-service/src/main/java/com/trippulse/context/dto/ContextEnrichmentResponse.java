package com.trippulse.context.dto;

import java.util.List;

public record ContextEnrichmentResponse(
        GeoLocation location,
        WeatherSummary weather,
        List<Place> places,
        ServiceStatus status,
        List<ServiceWarning> warnings
) {
}
