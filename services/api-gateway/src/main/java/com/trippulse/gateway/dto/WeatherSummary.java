package com.trippulse.gateway.dto;

import java.util.List;

public record WeatherSummary(
        String timezone,
        String summary,
        int maxRainProbability,
        double avgTempC,
        boolean indoorRecommended,
        String bikeRainAdvisory,
        List<HourlyForecast> hourly
) {
}
