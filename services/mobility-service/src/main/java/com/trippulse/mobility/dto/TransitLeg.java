package com.trippulse.mobility.dto;

import java.time.OffsetDateTime;

public record TransitLeg(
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
