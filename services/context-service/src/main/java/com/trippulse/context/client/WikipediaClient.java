package com.trippulse.context.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.trippulse.context.dto.Place;
import com.trippulse.context.dto.PlaceCategory;
import com.trippulse.context.dto.PlaceSource;
import com.trippulse.context.dto.ServiceStatus;
import com.trippulse.context.dto.SpotContextResponse;
import com.trippulse.context.service.SpotNotFoundException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class WikipediaClient {

    private final RestClient restClient;

    public WikipediaClient(@Qualifier("contextRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @CircuitBreaker(name = "wikipedia")
    @Retry(name = "wikipedia")
    public List<Place> fetchNearbyPlaces(String lang, double lat, double lon, int radiusMeters, int limit) {
        URI geoUri = UriComponentsBuilder.fromUriString(wikiApiUrl(lang))
                .queryParam("action", "query")
                .queryParam("list", "geosearch")
                .queryParam("gscoord", lat + "|" + lon)
                .queryParam("gsradius", Math.min(radiusMeters, 10000))
                .queryParam("gslimit", limit)
                .queryParam("format", "json")
                .build()
                .encode()
                .toUri();
        JsonNode geoRoot = getAndCheckError(geoUri, lang);
        JsonNode results = geoRoot.path("query").path("geosearch");
        if (!results.isArray() || results.isEmpty()) {
            return List.of();
        }

        Map<Long, Integer> distances = new HashMap<>();
        List<Long> pageIds = new ArrayList<>();
        for (JsonNode item : results) {
            long pageId = item.path("pageid").asLong(-1);
            if (pageId > 0) {
                pageIds.add(pageId);
                distances.put(pageId, (int) Math.round(item.path("dist").asDouble(0.0)));
            }
        }
        if (pageIds.isEmpty()) {
            return List.of();
        }

        String joinedIds = pageIds.stream().map(String::valueOf).collect(Collectors.joining("|"));
        URI summaryUri = UriComponentsBuilder.fromUriString(wikiApiUrl(lang))
                .queryParam("action", "query")
                .queryParam("prop", "extracts|coordinates|pageimages|info")
                .queryParam("exintro", 1)
                .queryParam("explaintext", 1)
                .queryParam("exsentences", 2)
                .queryParam("inprop", "url")
                .queryParam("pithumbsize", 400)
                .queryParam("pageids", joinedIds)
                .queryParam("format", "json")
                .build()
                .encode()
                .toUri();
        JsonNode summaryRoot = getAndCheckError(summaryUri, lang);
        JsonNode pages = summaryRoot.path("query").path("pages");
        if (!pages.isObject()) {
            return List.of();
        }

        List<Place> places = new ArrayList<>();
        pages.properties().forEach(entry -> {
            JsonNode page = entry.getValue();
            if (page.has("missing")) {
                return;
            }
            long pageId = page.path("pageid").asLong(-1);
            if (pageId <= 0) {
                return;
            }
            String title = page.path("title").asText();
            String extract = textOrNull(page, "extract");
            String fullUrl = textOrNull(page, "fullurl");
            String thumbUrl = page.path("thumbnail").hasNonNull("source")
                    ? page.path("thumbnail").get("source").asText()
                    : null;
            double pLat = lat;
            double pLon = lon;
            if (page.path("coordinates").isArray() && !page.path("coordinates").isEmpty()) {
                JsonNode coord = page.path("coordinates").get(0);
                pLat = coord.path("lat").asDouble(lat);
                pLon = coord.path("lon").asDouble(lon);
            }
            PlaceCategory category = classifyCategory(title, extract);
            boolean indoor = isLikelyIndoor(category, title);
            places.add(new Place(
                    "wiki-" + lang + "-" + pageId,
                    title,
                    category,
                    pLat,
                    pLon,
                    distances.getOrDefault(pageId, 0),
                    indoor,
                    PlaceSource.WIKIPEDIA,
                    pageId,
                    lang,
                    extract,
                    thumbUrl,
                    fullUrl,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null
            ));
        });
        return places;
    }

    @CircuitBreaker(name = "wikipedia")
    @Retry(name = "wikipedia")
    public SpotContextResponse fetchSpotDetail(String wikiLang, long pageId, String targetLang) {
        String effectiveTarget = (targetLang == null || targetLang.isBlank()) ? "en" : targetLang.toLowerCase(Locale.ROOT);
        URI uri = UriComponentsBuilder.fromUriString(wikiApiUrl(wikiLang))
                .queryParam("action", "query")
                .queryParam("prop", "extracts|langlinks|pageimages|info")
                .queryParam("exintro", 1)
                .queryParam("explaintext", 1)
                .queryParam("lllang", effectiveTarget)
                .queryParam("pithumbsize", 400)
                .queryParam("inprop", "url")
                .queryParam("pageids", pageId)
                .queryParam("format", "json")
                .build()
                .encode()
                .toUri();
        JsonNode root = getAndCheckError(uri, wikiLang);
        JsonNode page = root.path("query").path("pages").path(String.valueOf(pageId));
        if (page.isMissingNode() || page.has("missing")) {
            throw new SpotNotFoundException("Wikipedia page not found: " + wikiLang + ":" + pageId);
        }

        String title = page.path("title").asText();
        String extract = page.path("extract").asText("");
        String thumbnailUrl = page.path("thumbnail").hasNonNull("source")
                ? page.path("thumbnail").get("source").asText()
                : null;
        String sourceUrl = page.path("fullurl").asText("https://" + wikiLang + ".wikipedia.org/?curid=" + pageId);

        if (effectiveTarget.equalsIgnoreCase(wikiLang)) {
            return new SpotContextResponse(
                    pageId, title, wikiLang, effectiveTarget, true, extract,
                    thumbnailUrl, sourceUrl, ServiceStatus.COMPLETE, List.of());
        }

        JsonNode langLinks = page.path("langlinks");
        if (langLinks.isArray() && !langLinks.isEmpty()) {
            String targetTitle = langLinks.get(0).path("*").asText(null);
            if (targetTitle != null && !targetTitle.isBlank()) {
                try {
                    URI targetUri = UriComponentsBuilder.fromUriString(wikiApiUrl(effectiveTarget))
                            .queryParam("action", "query")
                            .queryParam("prop", "extracts|pageimages|info")
                            .queryParam("exintro", 1)
                            .queryParam("explaintext", 1)
                            .queryParam("pithumbsize", 400)
                            .queryParam("inprop", "url")
                            .queryParam("titles", targetTitle)
                            .queryParam("format", "json")
                            .build()
                            .encode()
                            .toUri();
                    JsonNode targetRoot = getAndCheckError(targetUri, effectiveTarget);
                    JsonNode targetPages = targetRoot.path("query").path("pages");
                    if (targetPages.isObject() && targetPages.elements().hasNext()) {
                        JsonNode targetPage = targetPages.elements().next();
                        if (!targetPage.has("missing")) {
                            String tExtract = targetPage.path("extract").asText(extract);
                            String tThumb = targetPage.path("thumbnail").hasNonNull("source")
                                    ? targetPage.path("thumbnail").get("source").asText()
                                    : thumbnailUrl;
                            String tUrl = targetPage.path("fullurl").asText(sourceUrl);
                            String tTitle = targetPage.path("title").asText(targetTitle);
                            return new SpotContextResponse(
                                    pageId, tTitle, wikiLang, effectiveTarget, true, tExtract,
                                    tThumb, tUrl, ServiceStatus.COMPLETE, List.of());
                        }
                    }
                } catch (WikipediaDegradedException ignored) {
                    // Fall back to local-language article below.
                }
            }
        }

        return new SpotContextResponse(
                pageId, title, wikiLang, effectiveTarget, false, extract,
                thumbnailUrl, sourceUrl, ServiceStatus.COMPLETE, List.of());
    }

    private JsonNode getAndCheckError(URI uri, String lang) {
        JsonNode root;
        try {
            root = restClient.get().uri(uri).retrieve().body(JsonNode.class);
        } catch (RuntimeException ex) {
            throw new WikipediaDegradedException("Wikipedia (" + lang + ") request failed: " + ex.getMessage(), ex);
        }
        if (root == null) {
            throw new WikipediaDegradedException("Wikipedia (" + lang + ") returned empty response");
        }
        if (root.has("error")) {
            JsonNode err = root.get("error");
            String code = err.path("code").asText("wikipedia-error");
            String info = err.path("info").asText("");
            throw new WikipediaDegradedException("Wikipedia (" + lang + ") error " + code + ": " + info);
        }
        return root;
    }

    private String wikiApiUrl(String lang) {
        return "https://" + lang.toLowerCase(Locale.ROOT) + ".wikipedia.org/w/api.php";
    }

    private PlaceCategory classifyCategory(String title, String extract) {
        String text = ((title == null ? "" : title) + " " + (extract == null ? "" : extract))
                .toLowerCase(Locale.ROOT);
        if (text.contains("einkaufszentrum") || text.contains("shopping") || text.contains("mall")
                || text.contains("kaufhaus") || text.contains("einkaufspassage")
                || text.contains("einkaufsgalerie")) {
            return PlaceCategory.SIGHT;
        }
        if (text.contains("museum") || text.contains("museen") || text.contains("kunsthalle")
                || text.contains("kunstgalerie") || text.contains("gemäldegalerie")
                || text.contains("art gallery") || text.contains("ausstellung")
                || text.contains("pinakothek")) {
            return PlaceCategory.MUSEUM;
        }
        return PlaceCategory.SIGHT;
    }

    private boolean isLikelyIndoor(PlaceCategory category, String title) {
        if (category == PlaceCategory.MUSEUM) {
            return true;
        }
        String t = title == null ? "" : title.toLowerCase(Locale.ROOT);
        return t.contains("kirche") || t.contains("cathedral") || t.contains("dom")
                || t.contains("rathaus") || t.contains("hospiz") || t.contains("kreuz")
                || t.contains("palace") || t.contains("schloss");
    }

    private String textOrNull(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }
}
