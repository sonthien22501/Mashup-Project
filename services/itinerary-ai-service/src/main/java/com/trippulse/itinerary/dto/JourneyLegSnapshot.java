package com.trippulse.itinerary.dto;

import java.time.OffsetDateTime;

public record JourneyLegSnapshot(
        TransitLegMode mode,
        String lineName,
        String operatorName,
        String headsign,
        String fromName,
        String toName,
        OffsetDateTime departureTime,
        OffsetDateTime arrivalTime,
        String platform,
        boolean cancelled
) {
}
