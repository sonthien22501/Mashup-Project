package com.trippulse.context.controller;

import com.trippulse.context.dto.ContextEnrichmentResponse;
import com.trippulse.context.dto.PlaceCategory;
import com.trippulse.context.dto.SpotContextResponse;
import com.trippulse.context.dto.TravelMode;
import com.trippulse.context.service.ContextEnrichmentService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/context")
@Validated
public class ContextController {

    private static final String LANG_PATTERN = "^[a-z]{2}$";

    private final ContextEnrichmentService contextEnrichmentService;

    public ContextController(ContextEnrichmentService contextEnrichmentService) {
        this.contextEnrichmentService = contextEnrichmentService;
    }

    @GetMapping("/enrichment")
    public ContextEnrichmentResponse getContextEnrichment(
            @RequestParam @Size(min = 2, message = "destination must be at least 2 characters") String destination,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "WALK_TRANSIT") TravelMode travelMode,
            @RequestParam(defaultValue = "en") @Pattern(regexp = LANG_PATTERN, message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang,
            @RequestParam(required = false) @Min(500) @Max(15000) Integer radiusMeters,
            @RequestParam(required = false) List<PlaceCategory> categories,
            @RequestParam(required = false) @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
            @RequestParam(required = false) @DecimalMin("-180.0") @DecimalMax("180.0") Double lon,
            @RequestParam(required = false) @Pattern(regexp = "^[A-Z]{2}$", message = "countryCode must be a 2-letter uppercase ISO code") String countryCode,
            @RequestParam(required = false) String timezone
    ) {
        return contextEnrichmentService.enrich(
                destination, date, travelMode, targetLang, radiusMeters, categories,
                lat, lon, countryCode, timezone);
    }

    @GetMapping("/spots/{pageId}")
    public SpotContextResponse getSpotContext(
            @PathVariable long pageId,
            @RequestParam @Pattern(regexp = LANG_PATTERN, message = "wikiLang must be a 2-letter lowercase ISO 639-1 code") String wikiLang,
            @RequestParam(defaultValue = "en") @Pattern(regexp = LANG_PATTERN, message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang
    ) {
        return contextEnrichmentService.getSpotContext(pageId, wikiLang, targetLang);
    }
}
