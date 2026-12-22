package com.trippulse.mobility.dto;

import java.util.List;

public record Station(
        String id,
        String name,
        double lat,
        double lon,
        String countryCode,
        String timezone,
        List<String> modes,
        String placeType,
        String area
) {
    public Station(
            String id,
            String name,
            double lat,
            double lon,
            String countryCode,
            String timezone,
            List<String> modes
    ) {
        this(id, name, lat, lon, countryCode, timezone, modes, "STOP", null);
    }
}
