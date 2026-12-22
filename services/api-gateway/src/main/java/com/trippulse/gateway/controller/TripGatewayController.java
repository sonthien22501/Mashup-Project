package com.trippulse.gateway.controller;

import com.trippulse.gateway.config.CorrelationIdFilter;
import com.trippulse.gateway.dto.RefineTripRequest;
import com.trippulse.gateway.dto.SaveTripRequest;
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
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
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
        return orchestrationService.planTrip(request, CorrelationIdFilter.resolve(httpRequest));
    }

    @PostMapping("/refine")
    public TripPlanResponse refineTrip(
            @Valid @RequestBody RefineTripRequest request,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.refineTrip(request, CorrelationIdFilter.resolve(httpRequest));
    }

    @PostMapping("/save")
    @ResponseStatus(HttpStatus.CREATED)
    public TripPlanResponse saveTrip(
            @Valid @RequestBody SaveTripRequest request,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.saveTrip(request, CorrelationIdFilter.resolve(httpRequest));
    }

    @GetMapping("/code/{shortCode}")
    public TripPlanResponse getTripByCode(
            @PathVariable @Pattern(regexp = "^[A-Za-z0-9-]{4,16}$", message = "shortCode must be 4-16 alphanumeric/hyphen characters") String shortCode,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.getTripByCode(shortCode, CorrelationIdFilter.resolve(httpRequest));
    }

    @GetMapping("/{tripId}")
    public TripPlanResponse getTripById(
            @PathVariable UUID tripId,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.getTripById(tripId, CorrelationIdFilter.resolve(httpRequest));
    }

    @DeleteMapping("/{tripId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTripById(
            @PathVariable UUID tripId,
            HttpServletRequest httpRequest
    ) {
        orchestrationService.deleteTrip(tripId, CorrelationIdFilter.resolve(httpRequest));
    }

    @GetMapping("/stations")
    public StationSearchResponse autocompleteStations(
            @RequestParam @Size(min = 2, message = "query must be at least 2 characters") String query,
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) int limit,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.searchStations(query, limit, CorrelationIdFilter.resolve(httpRequest));
    }

    @GetMapping("/spots/{pageId}/story")
    public SpotStoryResponse getSpotStory(
            @PathVariable long pageId,
            @RequestParam @Pattern(regexp = LANG_PATTERN, message = "wikiLang must be a 2-letter lowercase ISO 639-1 code") String wikiLang,
            @RequestParam(defaultValue = "en") @Pattern(regexp = LANG_PATTERN, message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang,
            @RequestParam(required = false) String placeName,
            HttpServletRequest httpRequest
    ) {
        return orchestrationService.getSpotStory(pageId, wikiLang, targetLang, placeName, CorrelationIdFilter.resolve(httpRequest));
    }
}
