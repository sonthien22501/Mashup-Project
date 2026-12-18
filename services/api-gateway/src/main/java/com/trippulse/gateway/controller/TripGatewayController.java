package com.trippulse.gateway.controller;

import com.trippulse.gateway.config.CorrelationIdFilter;
import com.trippulse.gateway.dto.SpotStoryResponse;
import com.trippulse.gateway.dto.StationSearchResponse;
import com.trippulse.gateway.dto.TripPlanRequest;
import com.trippulse.gateway.dto.TripPlanResponse;
import com.trippulse.gateway.service.TripOrchestrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.slf4j.MDC;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trips")
@Validated
public class TripGatewayController {

    private static final String LANG_PATTERN = "^[a-z]{2}$";

    private final TripOrchestrationService orchestrationService;

    public TripGatewayController(TripOrchestrationService orchestrationService) {
        this.orchestrationService = orchestrationService;
    }

    @PostMapping("/plan")
    public TripPlanResponse planTrip(
            @Valid @RequestBody TripPlanRequest request,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.planTrip(request, resolveCorrelationId(httpRequest));
    }

    @GetMapping("/{tripId}")
    public TripPlanResponse getTripById(
            @PathVariable UUID tripId,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.getTripById(tripId, resolveCorrelationId(httpRequest));
    }

    @GetMapping("/stations")
    public StationSearchResponse autocompleteStations(
            @RequestParam @Size(min = 2, message = "query must be at least 2 characters") String query,
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) int limit,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.searchStations(query, limit, resolveCorrelationId(httpRequest));
    }

    @GetMapping("/spots/{pageId}/story")
    public SpotStoryResponse getSpotStory(
            @PathVariable long pageId,
            @RequestParam @Pattern(regexp = LANG_PATTERN, message = "wikiLang must be a 2-letter lowercase ISO 639-1 code") String wikiLang,
            @RequestParam(defaultValue = "en") @Pattern(regexp = LANG_PATTERN, message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang,
            @RequestParam(required = false) String placeName,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.getSpotStory(pageId, wikiLang, targetLang, placeName, resolveCorrelationId(httpRequest));
    }

    private String resolveCorrelationId(HttpServletRequest request) {
        String id = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (id != null && !id.isBlank()) {
            return id;
        }
        Object attr = request.getAttribute(CorrelationIdFilter.HEADER_NAME);
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        String header = request.getHeader(CorrelationIdFilter.HEADER_NAME);
        return (header != null && !header.isBlank()) ? header.trim() : UUID.randomUUID().toString();
    }
}
