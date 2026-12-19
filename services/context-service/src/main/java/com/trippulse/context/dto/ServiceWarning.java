package com.trippulse.context.dto;

public record ServiceWarning(
        String service,
        String code,
        String message,
        boolean fallbackUsed
) {
}
