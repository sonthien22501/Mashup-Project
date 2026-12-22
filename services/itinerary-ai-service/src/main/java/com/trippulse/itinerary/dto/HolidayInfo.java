package com.trippulse.itinerary.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record HolidayInfo(
        LocalDate date,
        String localName,
        String name,
        String countryCode,
        boolean global,
        List<String> counties,
        String advisory
) {
}
