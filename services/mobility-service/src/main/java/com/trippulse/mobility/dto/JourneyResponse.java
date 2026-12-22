package com.trippulse.mobility.dto;

import java.util.List;

public record JourneyResponse(
        Station originStation,
        Station destinationStation,
        String destinationTimezone,
        TravelMode travelMode,
        TransitFilter transitFilter,
        Journey outbound,
        Journey returnJourney,
        List<String> advisories,
        ServiceStatus status,
        List<ServiceWarning> warnings
) {
}
