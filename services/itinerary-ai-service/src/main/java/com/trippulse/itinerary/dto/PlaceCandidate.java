package com.trippulse.itinerary.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlaceCandidate(
        String id,
        String name,
        PlaceCategory category,
        double lat,
        double lon,
        boolean indoor,
        String summary,
        Double estimatedCostEur,
        Integer distanceMeters,
        String source,
        Long wikiPageId,
        String wikiLang,
        String thumbnailUrl,
        String sourceUrl,
        String cuisine,
        String openingHours,
        String website
) {
    public PlaceCandidate(
            String id,
            String name,
            PlaceCategory category,
            double lat,
            double lon,
            boolean indoor,
            String summary,
            Double estimatedCostEur
    ) {
        this(id, name, category, lat, lon, indoor, summary, estimatedCostEur,
                null, null, null, null, null, null, null, null, null);
    }
}
