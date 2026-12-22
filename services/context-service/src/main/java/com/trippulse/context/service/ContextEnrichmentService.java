package com.trippulse.context.service;

import com.trippulse.context.client.HolidayClient;
import com.trippulse.context.client.OpenMeteoClient;
import com.trippulse.context.client.PlacesClient;
import com.trippulse.context.client.PlacesProviderException;
import com.trippulse.context.client.WikipediaClient;
import com.trippulse.context.client.WikipediaDegradedException;
import com.trippulse.context.dto.ContextEnrichmentResponse;
import com.trippulse.context.dto.GeoLocation;
import com.trippulse.context.dto.HolidayInfo;
import com.trippulse.context.dto.Place;
import com.trippulse.context.dto.PlaceCategory;
import com.trippulse.context.dto.ServiceStatus;
import com.trippulse.context.dto.ServiceWarning;
import com.trippulse.context.dto.SpotContextResponse;
import com.trippulse.context.dto.TravelMode;
import com.trippulse.context.dto.WeatherSummary;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class ContextEnrichmentService {

    private static final String SERVICE_NAME = "context-service";
    private static final int RAIN_THRESHOLD_PERCENT = 60;
    private static final int WIKI_LIMIT = 10;

    private static final Map<String, String> COUNTRY_TO_WIKI_LANG = Map.ofEntries(
            Map.entry("DE", "de"),
            Map.entry("AT", "de"),
            Map.entry("CH", "de"),
            Map.entry("FR", "fr"),
            Map.entry("NL", "nl"),
            Map.entry("BE", "nl"),
            Map.entry("CZ", "cs"),
            Map.entry("IT", "it"),
            Map.entry("ES", "es"),
            Map.entry("PL", "pl"),
            Map.entry("DK", "da")
    );

    private final OpenMeteoClient openMeteoClient;
    private final WikipediaClient wikipediaClient;
    private final PlacesClient placesClient;
    private final HolidayClient holidayClient;

    public ContextEnrichmentService(
            OpenMeteoClient openMeteoClient,
            WikipediaClient wikipediaClient,
            PlacesClient placesClient,
            HolidayClient holidayClient) {
        this.openMeteoClient = openMeteoClient;
        this.wikipediaClient = wikipediaClient;
        this.placesClient = placesClient;
        this.holidayClient = holidayClient;
    }

    public ContextEnrichmentResponse enrich(
            String destination,
            LocalDate date,
            TravelMode travelMode,
            String targetLang,
            Integer radiusMeters,
            List<PlaceCategory> categories
    ) {
        return enrich(destination, date, travelMode, targetLang, radiusMeters, categories, null, null, null, null);
    }

    @Cacheable(
            value = "enrichment",
            key = "#destination.trim().toLowerCase() + '|' + #date + '|' + #travelMode + '|' + #targetLang + '|' + #radiusMeters + '|' + #categories + '|' + #lat + '|' + #lon + '|' + #countryCode + '|' + #timezone"
    )
    public ContextEnrichmentResponse enrich(
            String destination,
            LocalDate date,
            TravelMode travelMode,
            String targetLang,
            Integer radiusMeters,
            List<PlaceCategory> categories,
            Double lat,
            Double lon,
            String countryCode,
            String timezone
    ) {
        String trimmedDest = destination.trim();
        TravelMode effectiveMode = travelMode == null ? TravelMode.WALK_TRANSIT : travelMode;
        int effectiveRadius = radiusMeters != null ? radiusMeters : defaultRadiusFor(effectiveMode);

        GeoLocation location;
        boolean explicitTzBlank = timezone == null || timezone.isBlank();
        if (lat != null && lon != null) {
            String effectiveCountry = (countryCode != null && !countryCode.isBlank())
                    ? countryCode.trim().toUpperCase(Locale.ROOT)
                    : "DE";
            String effectiveTz = explicitTzBlank ? "Europe/Berlin" : timezone.trim();
            location = new GeoLocation(trimmedDest, lat, lon, effectiveCountry, null, effectiveTz);
        } else {
            location = openMeteoClient.geocode(trimmedDest)
                    .orElseThrow(() -> new LocationNotFoundException("Destination not found: " + trimmedDest));
        }

        List<ServiceWarning> warnings = new ArrayList<>();

        WeatherSummary weather = null;
        Optional<WeatherSummary> forecastOpt = openMeteoClient.fetchForecast(
                location.lat(), location.lon(), date, location.timezone());
        if (forecastOpt.isPresent()) {
            WeatherSummary raw = forecastOpt.get();
            if (lat != null && lon != null && explicitTzBlank && raw.timezone() != null && !raw.timezone().isBlank()) {
                location = new GeoLocation(
                        location.name(), location.lat(), location.lon(),
                        location.countryCode(), location.admin1(), raw.timezone());
            }
            boolean indoorRecommended = raw.maxRainProbability() >= RAIN_THRESHOLD_PERCENT;
            String bikeAdvisory = (effectiveMode == TravelMode.BIKE_TRANSIT && indoorRecommended)
                    ? "High rain probability (" + raw.maxRainProbability()
                    + "%) — consider going on foot instead of cycling."
                    : null;
            weather = new WeatherSummary(
                    raw.timezone(),
                    raw.summary(),
                    raw.maxRainProbability(),
                    raw.avgTempC(),
                    indoorRecommended,
                    bikeAdvisory,
                    raw.hourly()
            );
        } else {
            warnings.add(new ServiceWarning(
                    SERVICE_NAME,
                    "WEATHER_UNAVAILABLE",
                    "Weather forecast is unavailable for the requested date.",
                    false
            ));
        }

        String wikiLang = resolveWikiLang(location.countryCode());
        Map<String, Place> deduplicated = new LinkedHashMap<>();

        try {
            List<Place> wikiPlaces = wikipediaClient.fetchNearbyPlaces(
                    wikiLang, location.lat(), location.lon(), effectiveRadius, WIKI_LIMIT);
            addUnique(deduplicated, wikiPlaces);
        } catch (WikipediaDegradedException | CallNotPermittedException ex) {
            warnings.add(new ServiceWarning(
                    SERVICE_NAME,
                    "WIKIPEDIA_DEGRADED",
                    "Wikipedia GeoSearch degraded: " + ex.getMessage(),
                    true
            ));
        }

        try {
            List<Place> providerPlaces = placesClient.fetchPlaces(
                    location.lat(), location.lon(), effectiveRadius);
            addUnique(deduplicated, providerPlaces);
        } catch (PlacesProviderException | CallNotPermittedException ex) {
            warnings.add(new ServiceWarning(
                    SERVICE_NAME,
                    "PLACES_PROVIDER_DEGRADED",
                    "Places/Overpass provider unavailable; falling back to Wikipedia POIs.",
                    true
            ));
        }

        List<Place> places = new ArrayList<>(deduplicated.values());
        if (categories != null && !categories.isEmpty()) {
            Set<PlaceCategory> allowed = new HashSet<>(categories);
            places = new ArrayList<>(places.stream()
                    .filter(p -> allowed.contains(p.category()))
                    .toList());
        }
        places.sort(Comparator.comparingInt(Place::distanceMeters));

        HolidayInfo holiday = holidayClient.findHoliday(location.countryCode(), date).orElse(null);

        ServiceStatus status = warnings.isEmpty() ? ServiceStatus.COMPLETE : ServiceStatus.PARTIAL;
        return new ContextEnrichmentResponse(location, weather, places, holiday, status, warnings);
    }

    @Cacheable(value = "spotContext", key = "#wikiLang + ':' + #pageId + ':' + #targetLang")
    public SpotContextResponse getSpotContext(long pageId, String wikiLang, String targetLang) {
        String effectiveTarget = (targetLang == null || targetLang.isBlank()) ? "en" : targetLang;
        return wikipediaClient.fetchSpotDetail(wikiLang, pageId, effectiveTarget);
    }

    private int defaultRadiusFor(TravelMode travelMode) {
        return switch (travelMode) {
            case WALK_TRANSIT -> 3000;
            case BIKE_TRANSIT -> 6000;
            case CAR_TRANSIT -> 10000;
        };
    }

    private String resolveWikiLang(String countryCode) {
        if (countryCode == null || countryCode.isBlank()) {
            return "en";
        }
        return COUNTRY_TO_WIKI_LANG.getOrDefault(countryCode.trim().toUpperCase(Locale.ROOT), "en");
    }

    private void addUnique(Map<String, Place> target, List<Place> candidates) {
        if (candidates == null) {
            return;
        }
        for (Place p : candidates) {
            if (p != null && p.name() != null && !p.name().isBlank()) {
                String key = p.name().trim().toLowerCase(Locale.ROOT);
                target.putIfAbsent(key, p);
            }
        }
    }
}
