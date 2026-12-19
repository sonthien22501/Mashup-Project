package com.trippulse.context.dto;

public record GeoLocation(
        String name,
        double lat,
        double lon,
        String countryCode,
        String admin1,
        String timezone
) {
}
