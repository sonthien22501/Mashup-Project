package com.trippulse.itinerary.dto;

import java.util.List;

public record TransitSnapshot(
        StationSnapshot originStation,
        StationSnapshot destinationStation,
        JourneySnapshot outbound,
        JourneySnapshot returnJourney,
        List<String> advisories
) {
}
