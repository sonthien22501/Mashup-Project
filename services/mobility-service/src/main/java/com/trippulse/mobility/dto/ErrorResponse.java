package com.trippulse.mobility.dto;

import java.time.Instant;
import java.util.List;

public record ErrorResponse(
        String code,
        String message,
        List<String> details,
        Instant timestamp,
        String correlationId
) {
}
