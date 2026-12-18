package com.trippulse.gateway.dto;

public record HourlyForecast(
        String time,
        double temperatureC,
        int precipitationProbability,
        int weatherCode
) {
}
