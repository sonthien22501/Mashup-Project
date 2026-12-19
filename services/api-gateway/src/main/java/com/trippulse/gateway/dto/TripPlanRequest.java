package com.trippulse.gateway.dto;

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
        @Pattern(regexp = "^[a-z]{2}$", message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang,
        @NotNull @DecimalMin(value = "0.0", message = "budgetEur must be non-negative") Double budgetEur,
        List<String> interests
) {
    public TravelMode resolvedTravelMode() {
        return travelMode != null ? travelMode : TravelMode.WALK_TRANSIT;
    }

    public String resolvedTargetLang() {
        return (targetLang != null && !targetLang.isBlank()) ? targetLang : "en";
    }
}
