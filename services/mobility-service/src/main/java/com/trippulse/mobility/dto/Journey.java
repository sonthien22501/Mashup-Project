package com.trippulse.mobility.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record Journey(
        OffsetDateTime departureTime,
        OffsetDateTime arrivalTime,
        int durationMinutes,
        int transfers,
        List<TransitLeg> legs
) {
}
