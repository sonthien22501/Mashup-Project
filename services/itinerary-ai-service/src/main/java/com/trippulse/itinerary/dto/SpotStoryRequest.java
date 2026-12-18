package com.trippulse.itinerary.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record SpotStoryRequest(
        @NotNull Long pageId,
        @NotBlank String title,
        @NotBlank @Pattern(regexp = "^[a-z]{2}$", message = "wikiLang must be a 2-letter lowercase ISO 639-1 code") String wikiLang,
        @NotBlank @Pattern(regexp = "^[a-z]{2}$", message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang,
        @NotBlank String extract,
        String thumbnailUrl,
        @NotBlank String sourceUrl
) {
}
