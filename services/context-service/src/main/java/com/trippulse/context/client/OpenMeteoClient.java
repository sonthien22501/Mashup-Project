package com.trippulse.context.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.trippulse.context.dto.GeoLocation;
import com.trippulse.context.dto.HourlyForecast;
import com.trippulse.context.dto.WeatherSummary;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class OpenMeteoClient {

    private static final Logger log = LoggerFactory.getLogger(OpenMeteoClient.class);

    private final RestClient restClient;
    private final String geocodingBaseUrl;
    private final String forecastBaseUrl;

    public OpenMeteoClient(
            @Qualifier("contextRestClient") RestClient restClient,
            @Value("${trippulse.context.open-meteo.geocoding-base-url:https://geocoding-api.open-meteo.com}") String geocodingBaseUrl,
            @Value("${trippulse.context.open-meteo.forecast-base-url:https://api.open-meteo.com}") String forecastBaseUrl) {
        this.restClient = restClient;
        this.geocodingBaseUrl = geocodingBaseUrl;
        this.forecastBaseUrl = forecastBaseUrl;
    }

    @CircuitBreaker(name = "openMeteo")
    @Retry(name = "openMeteo")
    public Optional<GeoLocation> geocode(String destination) {
        URI uri = UriComponentsBuilder.fromUriString(geocodingBaseUrl)
                .path("/v1/search")
                .queryParam("name", destination)
                .queryParam("count", 3)
                .queryParam("language", "en")
                .queryParam("format", "json")
                .build()
                .encode()
                .toUri();
        JsonNode root = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        if (root == null || !root.has("results") || !root.get("results").isArray() || root.get("results").isEmpty()) {
            return Optional.empty();
        }
        JsonNode first = root.get("results").get(0);
        String name = first.path("name").asText(destination);
        double lat = first.path("latitude").asDouble();
        double lon = first.path("longitude").asDouble();
        String countryCode = first.path("country_code").asText("EN");
        String admin1 = first.hasNonNull("admin1") ? first.get("admin1").asText() : null;
        String timezone = first.path("timezone").asText("Europe/Berlin");
        return Optional.of(new GeoLocation(name, lat, lon, countryCode, admin1, timezone));
    }

    @CircuitBreaker(name = "openMeteo", fallbackMethod = "fetchForecastFallback")
    @Retry(name = "openMeteo")
    public Optional<WeatherSummary> fetchForecast(double lat, double lon, LocalDate date, String fallbackTimezone) {
        URI uri = UriComponentsBuilder.fromUriString(forecastBaseUrl)
                .path("/v1/forecast")
                .queryParam("latitude", lat)
                .queryParam("longitude", lon)
                .queryParam("hourly", "temperature_2m,precipitation_probability,weather_code")
                .queryParam("timezone", "auto")
                .queryParam("start_date", date.toString())
                .queryParam("end_date", date.toString())
                .build()
                .toUri();
        JsonNode root = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        if (root == null || !root.has("hourly")) {
            return Optional.empty();
        }
        String timezone = root.path("timezone").asText(fallbackTimezone);
        JsonNode hourly = root.get("hourly");
        JsonNode times = hourly.path("time");
        JsonNode temps = hourly.path("temperature_2m");
        JsonNode rain = hourly.path("precipitation_probability");
        JsonNode codes = hourly.path("weather_code");

        int count = Math.min(Math.min(times.size(), temps.size()), Math.min(rain.size(), codes.size()));
        if (count == 0) {
            return Optional.empty();
        }

        List<HourlyForecast> entries = new ArrayList<>(count);
        int maxRain = 0;
        double tempSum = 0.0;
        int dominantCode = 0;
        for (int i = 0; i < count; i++) {
            double t = temps.get(i).asDouble(0.0);
            int r = rain.get(i).asInt(0);
            int c = codes.get(i).asInt(0);
            entries.add(new HourlyForecast(times.get(i).asText(), t, r, c));
            tempSum += t;
            if (r >= maxRain) {
                maxRain = r;
                dominantCode = c;
            }
        }
        double avgTemp = Math.round((tempSum / count) * 10.0) / 10.0;
        String summary = describeWmoCode(dominantCode);
        return Optional.of(new WeatherSummary(timezone, summary, maxRain, avgTemp, false, null, entries));
    }

    @SuppressWarnings("unused")
    private Optional<WeatherSummary> fetchForecastFallback(
            double lat, double lon, LocalDate date, String fallbackTimezone, Throwable ex) {
        log.warn("Open-Meteo forecast unavailable for ({}, {}) on {}: {}", lat, lon, date, ex.getMessage());
        return Optional.empty();
    }

    private String describeWmoCode(int code) {
        if (code == 0) {
            return "Clear sky";
        }
        if (code <= 3) {
            return "Partly cloudy";
        }
        if (code == 45 || code == 48) {
            return "Foggy";
        }
        if (code >= 51 && code <= 57) {
            return "Drizzle expected";
        }
        if (code >= 61 && code <= 67) {
            return "Rain expected";
        }
        if (code >= 71 && code <= 77) {
            return "Snow expected";
        }
        if (code >= 80 && code <= 82) {
            return "Rain showers expected";
        }
        if (code >= 95) {
            return "Thunderstorms expected";
        }
        return "Mixed conditions";
    }
}
