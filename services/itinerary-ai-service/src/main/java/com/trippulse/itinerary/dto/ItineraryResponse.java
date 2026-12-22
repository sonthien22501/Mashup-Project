package com.trippulse.itinerary.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ItineraryResponse(
        UUID tripId,
        boolean saved,
        String shortCode,
        String origin,
        String destination,
        LocalDate date,
        String destinationTimezone,
        String countryCode,
        TravelMode travelMode,
        String targetLang,
        double budgetEur,
        double totalEstimatedCostEur,
        GenerationMode generationMode,
        String summary,
        String weatherAdvisory,
        String bikeAdvisory,
        TransitSnapshot transit,
        WeatherSnapshot weather,
        HolidayInfo holiday,
        List<PlaceCandidate> places,
        List<ItineraryItem> items,
        ServiceStatus status,
        List<ServiceWarning> warnings,
        Instant createdAt
) {
}
