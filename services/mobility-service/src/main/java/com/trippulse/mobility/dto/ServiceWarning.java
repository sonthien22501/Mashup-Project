package com.trippulse.mobility.dto;

public record ServiceWarning(
        String service,
        String code,
        String message,
        boolean fallbackUsed
) {
}
