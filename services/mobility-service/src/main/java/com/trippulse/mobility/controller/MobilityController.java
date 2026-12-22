package com.trippulse.mobility.controller;

import com.trippulse.mobility.dto.JourneyResponse;
import com.trippulse.mobility.dto.StationSearchResponse;
import com.trippulse.mobility.dto.TransitFilter;
import com.trippulse.mobility.dto.TravelMode;
import com.trippulse.mobility.service.MobilityService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;

@RestController
@RequestMapping("/api/v1/mobility")
@Validated
public class MobilityController {

    private static final String TIME_PATTERN = "^([01]\\d|2[0-3]):[0-5]\\d$";

    private final MobilityService mobilityService;

    public MobilityController(MobilityService mobilityService) {
        this.mobilityService = mobilityService;
    }

    @GetMapping("/stations")
    public StationSearchResponse searchStations(
            @RequestParam @Size(min = 2, message = "query must be at least 2 characters") String query,
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) int limit
    ) {
        return mobilityService.searchStations(query, limit);
    }

    @GetMapping("/journeys")
    public JourneyResponse planJourneys(
            @RequestParam @Size(min = 2, message = "origin must be at least 2 characters") String origin,
            @RequestParam @Size(min = 2, message = "destination must be at least 2 characters") String destination,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @Pattern(regexp = TIME_PATTERN, message = "departureTime must match HH:mm") String departureTime,
            @RequestParam(required = false) @Pattern(regexp = TIME_PATTERN, message = "returnTime must match HH:mm") String returnTime,
            @RequestParam(defaultValue = "WALK_TRANSIT") TravelMode travelMode,
            @RequestParam(defaultValue = "REGIONAL_ONLY") TransitFilter transitFilter,
            @RequestParam(required = false) @DecimalMin("-90.0") @DecimalMax("90.0") Double originLat,
            @RequestParam(required = false) @DecimalMin("-180.0") @DecimalMax("180.0") Double originLon,
            @RequestParam(required = false) @DecimalMin("-90.0") @DecimalMax("90.0") Double destinationLat,
            @RequestParam(required = false) @DecimalMin("-180.0") @DecimalMax("180.0") Double destinationLon
    ) {
        LocalTime dep = LocalTime.parse(departureTime);
        LocalTime ret = returnTime == null ? null : LocalTime.parse(returnTime);
        return mobilityService.planJourneys(
                origin, destination, date, dep, ret, travelMode,
                transitFilter, originLat, originLon, destinationLat, destinationLon);
    }
}
