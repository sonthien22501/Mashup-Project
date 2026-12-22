package com.trippulse.gateway.dto;

import java.util.List;

public record Place(
        String id,
        String name,
        PlaceCategory category,
        double lat,
        double lon,
        int distanceMeters,
        boolean indoor,
        PlaceSource source,
        Long pageId,
        String wikiLang,
        String summary,
        String thumbnailUrl,
        String sourceUrl,
        Double rating,
        Integer reviewCount,
        String priceLevel,
        String cuisine,
        String openingHours,
        List<String> reviewSnippets,
        String address,
        String phone,
        List<String> dietaryOptions,
        List<String> facilities
) {
    public Place(
            String id,
            String name,
            PlaceCategory category,
            double lat,
            double lon,
            int distanceMeters,
            boolean indoor,
            PlaceSource source,
            Long pageId,
            String wikiLang,
            String summary,
            String thumbnailUrl,
            String sourceUrl,
            Double rating,
            Integer reviewCount,
            String priceLevel,
            String cuisine,
            String openingHours,
            List<String> reviewSnippets
    ) {
        this(id, name, category, lat, lon, distanceMeters, indoor, source, pageId, wikiLang,
                summary, thumbnailUrl, sourceUrl, rating, reviewCount, priceLevel, cuisine,
                openingHours, reviewSnippets, null, null, null, null);
    }
}
