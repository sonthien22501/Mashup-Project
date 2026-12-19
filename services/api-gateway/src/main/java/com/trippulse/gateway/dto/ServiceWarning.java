package com.trippulse.gateway.dto;

public record ServiceWarning(
        String service,
        String code,
        String message,
        boolean fallbackUsed
) {
}
