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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
        List<Place> museums = null;
        List<Place> dining = null;
        RuntimeException museumEx = null;
        RuntimeException diningEx = null;
        try {
            museums = queryGeoapifyCategory(lat, lon, radiusMeters, "entertainment.museum", 8);
        } catch (RuntimeException ex) {
            museumEx = ex;
        }
        try {
            dining = queryGeoapifyCategory(lat, lon, radiusMeters, "catering.restaurant,catering.cafe", 10);
        } catch (RuntimeException ex) {
            diningEx = ex;
        }
        if (museums == null && dining == null) {
            RuntimeException cause = museumEx != null ? museumEx : diningEx;
            throw new PlacesProviderException("Geoapify Places request failed: " + cause.getMessage(), cause);
        }
        Map<String, Place> merged = new LinkedHashMap<>();
        if (museums != null) {
            for (Place place : museums) {
                merged.putIfAbsent(place.id(), place);
            }
        }
        if (dining != null) {
            for (Place place : dining) {
                merged.putIfAbsent(place.id(), place);
            }
        }
        return new ArrayList<>(merged.values());
    }

    private List<Place> queryGeoapifyCategory(double lat, double lon, int radiusMeters, String categories, int limit) {
        URI uri = UriComponentsBuilder.fromUriString(placesBaseUrl)
                .path("/v2/places")
                .queryParam("categories", categories)
                .queryParam("filter", String.format(Locale.ROOT, "circle:%f,%f,%d", lon, lat, radiusMeters))
                .queryParam("bias", String.format(Locale.ROOT, "proximity:%f,%f", lon, lat))
                .queryParam("limit", limit)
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
            String address = textOrNull(props, "address_line2");
            if (address == null) {
                address = textOrNull(props, "formatted");
            }
            String phone = textOrNull(props.path("contact"), "phone");
            List<String> dietaryOptions = extractGeoapifyDietary(props.path("catering").path("diet"));
            List<String> facilities = extractGeoapifyFacilities(props.path("facilities"));
            places.add(new Place(
                    id, name, category, pLat, pLon,
                    haversineMeters(lat, lon, pLat, pLon),
                    true,
                    PlaceSource.GEOAPIFY,
                    null, null, null, null,
                    textOrNull(props, "website"),
                    null, null, null,
                    props.hasNonNull("catering") ? textOrNull(props.path("catering"), "cuisine") : null,
                    textOrNull(props, "opening_hours"),
                    null,
                    address,
                    phone,
                    dietaryOptions,
                    facilities
            ));
        }
        return places;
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
                String street = textOrNull(tags, "addr:street");
                String houseNumber = textOrNull(tags, "addr:housenumber");
                String address = street != null
                        ? (houseNumber != null ? street + " " + houseNumber : street)
                        : null;
                String phone = firstNonBlank(textOrNull(tags, "contact:phone"), textOrNull(tags, "phone"));
                List<String> dietaryOptions = extractOverpassDietary(tags);
                List<String> facilities = extractOverpassFacilities(tags);
                places.add(new Place(
                        id, name, category, pLat, pLon,
                        haversineMeters(lat, lon, pLat, pLon),
                        true,
                        PlaceSource.OVERPASS,
                        null, null, null, null,
                        textOrNull(tags, "website"),
                        null, null, null,
                        textOrNull(tags, "cuisine"),
                        textOrNull(tags, "opening_hours"),
                        null,
                        address,
                        phone,
                        dietaryOptions,
                        facilities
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

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        String value = node.get(field).asText().trim();
        return value.isEmpty() ? null : value;
    }

    private static String firstNonBlank(String primary, String fallback) {
        return primary != null && !primary.isBlank() ? primary : fallback;
    }

    private static List<String> extractGeoapifyDietary(JsonNode dietNode) {
        if (dietNode == null || !dietNode.isObject()) {
            return null;
        }
        List<String> options = new ArrayList<>();
        if (dietNode.path("vegetarian").asBoolean(false)) {
            options.add("Vegetarian");
        }
        if (dietNode.path("vegan").asBoolean(false)) {
            options.add("Vegan");
        }
        if (dietNode.path("halal").asBoolean(false)) {
            options.add("Halal");
        }
        if (dietNode.path("kosher").asBoolean(false)) {
            options.add("Kosher");
        }
        if (dietNode.path("gluten_free").asBoolean(false)) {
            options.add("Gluten-free");
        }
        return options.isEmpty() ? null : List.copyOf(options);
    }

    private static List<String> extractGeoapifyFacilities(JsonNode facilitiesNode) {
        if (facilitiesNode == null || !facilitiesNode.isObject()) {
            return null;
        }
        List<String> items = new ArrayList<>();
        if (facilitiesNode.path("outdoor_seating").asBoolean(false)) {
            items.add("Outdoor seating");
        }
        if (facilitiesNode.path("wheelchair").asBoolean(false)) {
            items.add("Wheelchair accessible");
        }
        return items.isEmpty() ? null : List.copyOf(items);
    }

    private static List<String> extractOverpassDietary(JsonNode tags) {
        List<String> options = new ArrayList<>();
        if ("yes".equalsIgnoreCase(tags.path("diet:vegetarian").asText(""))) {
            options.add("Vegetarian");
        }
        if ("yes".equalsIgnoreCase(tags.path("diet:vegan").asText(""))) {
            options.add("Vegan");
        }
        return options.isEmpty() ? null : List.copyOf(options);
    }

    private static List<String> extractOverpassFacilities(JsonNode tags) {
        List<String> items = new ArrayList<>();
        if ("yes".equalsIgnoreCase(tags.path("outdoor_seating").asText(""))) {
            items.add("Outdoor seating");
        }
        String wheelchair = tags.path("wheelchair").asText("");
        if ("yes".equalsIgnoreCase(wheelchair) || "limited".equalsIgnoreCase(wheelchair)) {
            items.add("Wheelchair accessible");
        }
        return items.isEmpty() ? null : List.copyOf(items);
    }
}
