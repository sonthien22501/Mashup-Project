package com.trippulse.mobility.dto;

import java.util.List;

public record Station(
        String id,
        String name,
        double lat,
        double lon,
        String countryCode,
        String timezone,
        List<String> modes
) {
}
