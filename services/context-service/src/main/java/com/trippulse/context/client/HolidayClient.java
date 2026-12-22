package com.trippulse.context.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.trippulse.context.dto.HolidayInfo;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class HolidayClient {

    private static final Logger log = LoggerFactory.getLogger(HolidayClient.class);

    private final RestClient restClient;
    private final String holidaysBaseUrl;
    // shortcut: in-memory Caffeine cache resets on restart, move to Redis when running >1 instance
    private final Cache<String, List<HolidayInfo>> yearCache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(24))
            .maximumSize(100)
            .build();

    public HolidayClient(
            @Qualifier("contextRestClient") RestClient restClient,
            @Value("${trippulse.context.holidays.base-url:https://date.nager.at}") String holidaysBaseUrl) {
        this.restClient = restClient;
        this.holidaysBaseUrl = holidaysBaseUrl;
    }

    @CircuitBreaker(name = "holidays", fallbackMethod = "findHolidayFallback")
    public Optional<HolidayInfo> findHoliday(String countryCode, LocalDate date) {
        if (countryCode == null || countryCode.isBlank() || date == null
                || holidaysBaseUrl == null || holidaysBaseUrl.isBlank()) {
            return Optional.empty();
        }
        String cc = countryCode.trim().toUpperCase(Locale.ROOT);
        String cacheKey = cc + ":" + date.getYear();
        List<HolidayInfo> holidays = yearCache.getIfPresent(cacheKey);
        if (holidays == null) {
            holidays = fetchYearHolidays(cc, date.getYear());
            if (holidays == null) {
                return Optional.empty();
            }
            yearCache.put(cacheKey, holidays);
        }
        return holidays.stream()
                .filter(h -> date.equals(h.date()))
                .findFirst();
    }

    @SuppressWarnings("unused")
    private Optional<HolidayInfo> findHolidayFallback(String countryCode, LocalDate date, Throwable ex) {
        log.debug("Holiday lookup degraded for {} on {}: {}", countryCode, date, ex.getMessage());
        return Optional.empty();
    }

    private List<HolidayInfo> fetchYearHolidays(String countryCode, int year) {
        try {
            URI uri = UriComponentsBuilder.fromUriString(holidaysBaseUrl)
                    .path("/api/v3/PublicHolidays/{year}/{countryCode}")
                    .buildAndExpand(year, countryCode)
                    .toUri();
            JsonNode root = restClient.get().uri(uri).retrieve().body(JsonNode.class);
            if (root == null || !root.isArray()) {
                return List.of();
            }
            List<HolidayInfo> results = new ArrayList<>();
            for (JsonNode item : root) {
                String dateStr = item.path("date").asText(null);
                if (dateStr == null || dateStr.isBlank()) {
                    continue;
                }
                LocalDate parsedDate = LocalDate.parse(dateStr);
                String localName = item.path("localName").asText("");
                String name = item.path("name").asText(localName);
                String cc = item.path("countryCode").asText(countryCode);
                boolean global = item.path("global").asBoolean(true);
                List<String> counties = null;
                if (item.hasNonNull("counties") && item.get("counties").isArray() && !item.get("counties").isEmpty()) {
                    List<String> parsedCounties = new ArrayList<>();
                    for (JsonNode c : item.get("counties")) {
                        if (c.isTextual() && !c.asText().isBlank()) {
                            parsedCounties.add(c.asText());
                        }
                    }
                    if (!parsedCounties.isEmpty()) {
                        counties = List.copyOf(parsedCounties);
                    }
                }
                String advisory = buildAdvisory(cc, name, localName, global, counties);
                results.add(new HolidayInfo(parsedDate, localName, name, cc, global, counties, advisory));
            }
            return List.copyOf(results);
        } catch (RuntimeException ex) {
            log.warn("Nager.Date holiday lookup failed for {}/{}: {}", countryCode, year, ex.getMessage());
            return null;
        }
    }

    private String buildAdvisory(
            String countryCode,
            String name,
            String localName,
            boolean global,
            List<String> counties) {
        String displayName = (localName != null && !localName.isBlank() && !localName.equalsIgnoreCase(name))
                ? name + " / " + localName
                : name;
        if (global) {
            return "Public holiday in " + countryCode + " (" + displayName
                    + ") — many shops, museums, and restaurants may have reduced hours or be closed.";
        }
        String regionScope = (counties != null && !counties.isEmpty())
                ? " (" + String.join(", ", counties) + ")"
                : "";
        return "Regional public holiday in " + countryCode + regionScope + " (" + displayName
                + ") — some local shops, museums, and restaurants may have reduced hours or be closed.";
    }
}
