package com.trippulse.context.dto;

import java.util.List;

public record SpotContextResponse(
        long pageId,
        String title,
        String wikiLang,
        String targetLang,
        boolean hasTargetLangArticle,
        String extract,
        String thumbnailUrl,
        String sourceUrl,
        ServiceStatus status,
        List<ServiceWarning> warnings
) {
}
