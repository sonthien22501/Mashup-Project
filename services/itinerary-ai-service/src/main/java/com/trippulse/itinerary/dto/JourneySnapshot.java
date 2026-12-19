package com.trippulse.itinerary.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record JourneySnapshot(
        OffsetDateTime departureTime,
        OffsetDateTime arrivalTime,
        int durationMinutes,
        int transfers,
        List<JourneyLegSnapshot> legs
) {
}
