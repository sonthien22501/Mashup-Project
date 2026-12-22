package com.trippulse.gateway.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record SaveTripRequest(
        @NotBlank @Size(min = 2) String origin,
        @NotBlank @Size(min = 2) String destination,
        @NotNull LocalDate date,
        @NotBlank String destinationTimezone,
        @NotBlank String countryCode,
        @NotNull TravelMode travelMode,
        @NotBlank @Pattern(regexp = "^[a-z]{2}$") String targetLang,
        JourneySummary transit,
        WeatherSummary weather,
        HolidayInfo holiday,
        @NotNull List<Place> places,
        @NotNull @Valid ItinerarySummary itinerary,
        ServiceStatus status,
        List<ServiceWarning> warnings
) {
}
