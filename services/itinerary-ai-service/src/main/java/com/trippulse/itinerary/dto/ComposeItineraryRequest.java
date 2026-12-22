package com.trippulse.itinerary.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record ComposeItineraryRequest(
        @NotBlank @Size(min = 2, message = "origin must be at least 2 characters") String origin,
        @NotBlank @Size(min = 2, message = "destination must be at least 2 characters") String destination,
        @NotNull LocalDate date,
        @NotBlank String destinationTimezone,
        @NotBlank String countryCode,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "startTime must match HH:mm") String startTime,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "endTime must match HH:mm") String endTime,
        @NotNull TravelMode travelMode,
        @NotBlank @Pattern(regexp = "^[a-z]{2}$", message = "targetLang must be a 2-letter lowercase ISO 639-1 code") String targetLang,
        @NotNull @DecimalMin(value = "0.0", message = "budgetEur must be non-negative") Double budgetEur,
        List<String> interests,
        TransitSnapshot transit,
        WeatherSnapshot weather,
        @NotNull List<PlaceCandidate> places,
        @Size(max = 300, message = "customInstruction must be at most 300 characters") String customInstruction,
        List<String> pinnedPlaceIds
) {
    public ComposeItineraryRequest(
            String origin,
            String destination,
            LocalDate date,
            String destinationTimezone,
            String countryCode,
            String startTime,
            String endTime,
            TravelMode travelMode,
            String targetLang,
            Double budgetEur,
            List<String> interests,
            TransitSnapshot transit,
            WeatherSnapshot weather,
            List<PlaceCandidate> places
    ) {
        this(origin, destination, date, destinationTimezone, countryCode, startTime, endTime,
                travelMode, targetLang, budgetEur, interests, transit, weather, places, null, null);
    }
}
