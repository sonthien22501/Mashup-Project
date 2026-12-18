package com.trippulse.gateway.dto;

public record ItineraryItem(
        String placeId,
        String title,
        PlaceCategory category,
        String startTime,
        String endTime,
        double estimatedCostEur,
        boolean indoor,
        String rationale
) {
}
