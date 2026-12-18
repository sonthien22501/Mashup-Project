package com.trippulse.context.dto;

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
        List<String> reviewSnippets
) {
}
