package com.trippulse.itinerary.dto;

import java.util.List;

public record SpotStoryResponse(
        long pageId,
        String title,
        String wikiLang,
        String targetLang,
        String thumbnailUrl,
        String sourceUrl,
        String whyFamous,
        List<String> historyHighlights,
        String visitorTip,
        String groundedSource,
        GenerationMode generationMode,
        boolean fallbackUsed,
        ServiceStatus status,
        List<ServiceWarning> warnings
) {
}
