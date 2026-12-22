package com.trippulse.itinerary.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record SaveItineraryRequest(
        @NotBlank @Size(min = 2) String origin,
        @NotBlank @Size(min = 2) String destination,
        @NotNull LocalDate date,
        @NotBlank String destinationTimezone,
        @NotBlank String countryCode,
        @NotNull TravelMode travelMode,
        @NotBlank @Pattern(regexp = "^[a-z]{2}$") String targetLang,
        @NotNull @DecimalMin("0.0") Double budgetEur,
        @NotNull @DecimalMin("0.0") Double totalEstimatedCostEur,
        @NotNull GenerationMode generationMode,
        String summary,
        String weatherAdvisory,
        String bikeAdvisory,
        TransitSnapshot transit,
        WeatherSnapshot weather,
        HolidayInfo holiday,
        @NotNull List<PlaceCandidate> places,
        @NotNull List<ItineraryItem> items,
        ServiceStatus status,
        List<ServiceWarning> warnings
) {
}
