package com.trippulse.itinerary.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record WeatherSnapshot(
        String timezone,
        int maxRainProbability,
        boolean indoorRecommended,
        String summary,
        Double avgTempC,
        String bikeRainAdvisory
) {
    public WeatherSnapshot(
            String timezone,
            int maxRainProbability,
            boolean indoorRecommended,
            String summary
    ) {
        this(timezone, maxRainProbability, indoorRecommended, summary, null, null);
    }
}
