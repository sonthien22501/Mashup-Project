package com.trippulse.itinerary.dto;

import java.util.List;

public record StationSnapshot(
        String id,
        String name,
        double lat,
        double lon,
        String countryCode,
        String timezone,
        List<String> modes
) {
}
