package com.trippulse.itinerary.dto;

public record ServiceWarning(
        String service,
        String code,
        String message,
        boolean fallbackUsed
) {
}
