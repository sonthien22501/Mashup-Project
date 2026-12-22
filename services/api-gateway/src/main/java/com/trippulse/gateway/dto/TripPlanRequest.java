package com.trippulse.gateway.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record TripPlanRequest(
        @NotBlank @Size(min = 2, message = "origin must be at least 2 characters") String origin,
        @NotBlank @Size(min = 2, message = "destination must be at least 2 characters") String destination,
        @NotNull LocalDate date,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "startTime must match HH:mm") String startTime,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "endTime must match HH:mm") String endTime,
        TravelMode travelMode,
        TransitFilter transitFilter,
        @Pattern(regexp = "^[a-z]{2}$", message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang,
        @NotNull @DecimalMin(value = "0.0", message = "budgetEur must be non-negative") Double budgetEur,
        List<String> interests,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double originLat,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double originLon,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double destinationLat,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double destinationLon,
        @Pattern(regexp = "^[A-Z]{2}$", message = "destinationCountryCode must be a 2-letter uppercase ISO code") String destinationCountryCode,
        String destinationTimezone
) {
    public TripPlanRequest(
            String origin,
            String destination,
            LocalDate date,
            String startTime,
            String endTime,
            TravelMode travelMode,
            String targetLang,
            Double budgetEur,
            List<String> interests
    ) {
        this(origin, destination, date, startTime, endTime, travelMode, null, targetLang, budgetEur, interests,
                null, null, null, null, null, null);
    }

    public TravelMode resolvedTravelMode() {
        return travelMode != null ? travelMode : TravelMode.WALK_TRANSIT;
    }

    public TransitFilter resolvedTransitFilter() {
        return transitFilter != null ? transitFilter : TransitFilter.REGIONAL_ONLY;
    }

    public String resolvedTargetLang() {
        return (targetLang != null && !targetLang.isBlank()) ? targetLang : "en";
    }
}
