package com.trippulse.itinerary.dto;

public record PlaceCandidate(
        String id,
        String name,
        PlaceCategory category,
        double lat,
        double lon,
        boolean indoor,
        String summary,
        Double estimatedCostEur
) {
}
