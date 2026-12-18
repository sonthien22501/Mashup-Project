package com.trippulse.context.dto;

public record HourlyForecast(
        String time,
        double temperatureC,
        int precipitationProbability,
        int weatherCode
) {
}
