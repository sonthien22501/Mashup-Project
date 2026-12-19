package com.trippulse.context.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.trippulse.context.dto.Place;
import com.trippulse.context.dto.PlaceCategory;
import com.trippulse.context.dto.PlaceSource;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class PlacesClient {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private final RestClient contextRestClient;
    private final RestClient overpassRestClient;
    private final String overpassBaseUrl;
    private final String placesBaseUrl;
    private final String placesApiKey;

    public PlacesClient(
            @Qualifier("contextRestClient") RestClient contextRestClient,
            @Qualifier("overpassRestClient") RestClient overpassRestClient,
            @Value("${trippulse.context.overpass.base-url:https://overpass-api.de/api/interpreter}") String overpassBaseUrl,
            @Value("${trippulse.context.places.base-url:}") String placesBaseUrl,
            @Value("${trippulse.context.places.api-key:}") String placesApiKey) {
        this.contextRestClient = contextRestClient;
        this.overpassRestClient = overpassRestClient;
        this.overpassBaseUrl = overpassBaseUrl;
        this.placesBaseUrl = placesBaseUrl;
        this.placesApiKey = placesApiKey;
    }

    @CircuitBreaker(name = "places")
    public List<Place> fetchPlaces(double lat, double lon, int radiusMeters) {
        if (placesApiKey != null && !placesApiKey.isBlank()
                && placesBaseUrl != null && !placesBaseUrl.isBlank()) {
            return fetchFromGeoapify(lat, lon, radiusMeters);
        }
        return fetchFromOverpass(lat, lon, radiusMeters);
    }

    private List<Place> fetchFromGeoapify(double lat, double lon, int radiusMeters) {
        try {
            URI uri = UriComponentsBuilder.fromUriString(placesBaseUrl)
                    .path("/v2/places")
                    .queryParam("categories", "catering.restaurant,catering.cafe,entertainment.museum")
                    .queryParam("filter", String.format(Locale.ROOT, "circle:%f,%f,%d", lon, lat, radiusMeters))
                    .queryParam("limit", 15)
                    .queryParam("apiKey", placesApiKey)
                    .build()
                    .toUri();
            JsonNode root = contextRestClient.get().uri(uri).retrieve().body(JsonNode.class);
            if (root == null || !root.path("features").isArray()) {
                return List.of();
            }
            List<Place> places = new ArrayList<>();
            for (JsonNode feature : root.path("features")) {
                JsonNode props = feature.path("properties");
                String name = props.path("name").asText("");
                if (name.isBlank()) {
                    continue;
                }
                double pLat = props.path("lat").asDouble(lat);
                double pLon = props.path("lon").asDouble(lon);
                String cats = props.path("categories").toString().toLowerCase(Locale.ROOT);
                PlaceCategory category = cats.contains("museum") ? PlaceCategory.MUSEUM
                        : cats.contains("cafe") ? PlaceCategory.CAFE
                        : PlaceCategory.RESTAURANT;
                String id = "geoapify-" + props.path("place_id").asText(String.valueOf(name.hashCode()));
                places.add(new Place(
                        id, name, category, pLat, pLon,
                        haversineMeters(lat, lon, pLat, pLon),
                        true,
                        PlaceSource.GEOAPIFY,
                        null, null, null, null,
                        props.hasNonNull("website") ? props.get("website").asText() : null,
                        null, null, null,
                        props.hasNonNull("catering") ? props.path("catering").path("cuisine").asText(null) : null,
                        props.hasNonNull("opening_hours") ? props.get("opening_hours").asText() : null,
                        null
                ));
            }
            return places;
        } catch (RuntimeException ex) {
            throw new PlacesProviderException("Geoapify Places request failed: " + ex.getMessage(), ex);
        }
    }

    private List<Place> fetchFromOverpass(double lat, double lon, int radiusMeters) {
        String query = String.format(
                Locale.ROOT,
                "[out:json][timeout:4];(" +
                        "node[\"amenity\"~\"restaurant|cafe\"](around:%d,%f,%f);" +
                        "way[\"amenity\"~\"restaurant|cafe\"](around:%d,%f,%f);" +
                        "node[\"tourism\"=\"museum\"](around:%d,%f,%f);" +
                        "way[\"tourism\"=\"museum\"](around:%d,%f,%f);" +
                        ");out center 15;",
                radiusMeters, lat, lon, radiusMeters, lat, lon, radiusMeters, lat, lon, radiusMeters, lat, lon
        );
        String formBody = "data=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
        try {
            JsonNode root = overpassRestClient.post()
                    .uri(overpassBaseUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formBody)
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null || !root.path("elements").isArray()) {
                return List.of();
            }
            List<Place> places = new ArrayList<>();
            for (JsonNode el : root.path("elements")) {
                JsonNode tags = el.path("tags");
                String name = tags.path("name").asText("");
                if (name.isBlank()) {
                    continue;
                }
                double pLat = el.has("lat") ? el.path("lat").asDouble() : el.path("center").path("lat").asDouble(Double.NaN);
                double pLon = el.has("lon") ? el.path("lon").asDouble() : el.path("center").path("lon").asDouble(Double.NaN);
                if (Double.isNaN(pLat) || Double.isNaN(pLon)) {
                    continue;
                }
                String amenity = tags.path("amenity").asText("");
                String tourism = tags.path("tourism").asText("");
                PlaceCategory category = "museum".equalsIgnoreCase(tourism) ? PlaceCategory.MUSEUM
                        : "cafe".equalsIgnoreCase(amenity) ? PlaceCategory.CAFE
                        : PlaceCategory.RESTAURANT;
                String id = "overpass-" + el.path("id").asText();
                places.add(new Place(
                        id, name, category, pLat, pLon,
                        haversineMeters(lat, lon, pLat, pLon),
                        true,
                        PlaceSource.OVERPASS,
                        null, null, null, null,
                        tags.hasNonNull("website") ? tags.get("website").asText() : null,
                        null, null, null,
                        tags.hasNonNull("cuisine") ? tags.get("cuisine").asText() : null,
                        tags.hasNonNull("opening_hours") ? tags.get("opening_hours").asText() : null,
                        null
                ));
            }
            return places;
        } catch (RuntimeException ex) {
            throw new PlacesProviderException("Overpass API request failed: " + ex.getMessage(), ex);
        }
    }

    static int haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return (int) Math.round(EARTH_RADIUS_METERS * c);
    }
}
