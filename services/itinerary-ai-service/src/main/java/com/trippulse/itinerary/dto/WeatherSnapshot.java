package com.trippulse.itinerary.dto;

public record WeatherSnapshot(
        String timezone,
        int maxRainProbability,
        boolean indoorRecommended,
        String summary
) {
}
