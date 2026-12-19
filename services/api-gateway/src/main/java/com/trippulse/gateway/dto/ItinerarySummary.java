package com.trippulse.gateway.dto;

import java.util.List;

public record ItinerarySummary(
        double budgetEur,
        double totalEstimatedCostEur,
        GenerationMode generationMode,
        String summary,
        String weatherAdvisory,
        String bikeAdvisory,
        List<ItineraryItem> items
) {
}
