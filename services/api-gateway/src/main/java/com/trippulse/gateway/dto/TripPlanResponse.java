package com.trippulse.gateway.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TripPlanResponse(
        UUID tripId,
        boolean saved,
        String shortCode,
        String origin,
        String destination,
        LocalDate date,
        ServiceStatus status,
        String correlationId,
        String destinationTimezone,
        String countryCode,
        TravelMode travelMode,
        String targetLang,
        JourneySummary transit,
        WeatherSummary weather,
        HolidayInfo holiday,
        List<Place> places,
        ItinerarySummary itinerary,
        List<ServiceWarning> warnings,
        Instant createdAt
) {
}
