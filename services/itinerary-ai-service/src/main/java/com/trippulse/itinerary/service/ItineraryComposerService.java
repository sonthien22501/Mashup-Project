package com.trippulse.itinerary.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trippulse.itinerary.client.LlmClient;
import com.trippulse.itinerary.dto.ComposeItineraryRequest;
import com.trippulse.itinerary.dto.GenerationMode;
import com.trippulse.itinerary.dto.HolidayInfo;
import com.trippulse.itinerary.dto.ItineraryItem;
import com.trippulse.itinerary.dto.ItineraryResponse;
import com.trippulse.itinerary.dto.PlaceCandidate;
import com.trippulse.itinerary.dto.PlaceCategory;
import com.trippulse.itinerary.dto.SaveItineraryRequest;
import com.trippulse.itinerary.dto.ServiceStatus;
import com.trippulse.itinerary.dto.ServiceWarning;
import com.trippulse.itinerary.dto.TransitSnapshot;
import com.trippulse.itinerary.dto.TravelMode;
import com.trippulse.itinerary.dto.WeatherSnapshot;
import com.trippulse.itinerary.entity.ItineraryEntity;
import com.trippulse.itinerary.repository.ItineraryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ItineraryComposerService {

    private static final Logger log = LoggerFactory.getLogger(ItineraryComposerService.class);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final String SERVICE_NAME = "itinerary-ai-service";
    private static final int MAX_SHORT_CODE_ATTEMPTS = 5;

    private final LlmClient llmClient;
    private final DeterministicItineraryFallback fallback;
    private final ItineraryRepository itineraryRepository;
    private final ObjectMapper objectMapper;
    private final ShortCodeGenerator shortCodeGenerator;

    public ItineraryComposerService(
            LlmClient llmClient,
            DeterministicItineraryFallback fallback,
            ItineraryRepository itineraryRepository,
            ObjectMapper objectMapper,
            ShortCodeGenerator shortCodeGenerator
    ) {
        this.llmClient = llmClient;
        this.fallback = fallback;
        this.itineraryRepository = itineraryRepository;
        this.objectMapper = objectMapper;
        this.shortCodeGenerator = shortCodeGenerator;
    }

    public ItineraryResponse compose(ComposeItineraryRequest request) {
        UUID tripId = UUID.randomUUID();
        Instant createdAt = Instant.now();
        List<PlaceCandidate> places = request.places() != null ? request.places() : List.of();
        List<ServiceWarning> warnings = new ArrayList<>();

        Optional<LlmDraft> llmDraft = tryComposeWithLlm(request, places);

        GenerationMode generationMode;
        ServiceStatus status;
        String summary;
        String weatherAdvisory;
        String bikeAdvisory;
        List<ItineraryItem> items;
        double totalCost;

        if (llmDraft.isPresent()) {
            LlmDraft draft = llmDraft.get();
            generationMode = GenerationMode.LLM;
            status = ServiceStatus.COMPLETE;
            summary = draft.summary();
            weatherAdvisory = draft.weatherAdvisory();
            bikeAdvisory = draft.bikeAdvisory();
            items = draft.items();
            totalCost = draft.totalEstimatedCostEur();
        } else {
            DeterministicItineraryFallback.FallbackDraft draft = fallback.build(request);
            generationMode = GenerationMode.DETERMINISTIC_FALLBACK;
            status = ServiceStatus.PARTIAL;
            summary = draft.summary();
            weatherAdvisory = draft.weatherAdvisory();
            bikeAdvisory = draft.bikeAdvisory();
            items = draft.items();
            totalCost = draft.totalEstimatedCostEur();
            warnings.add(new ServiceWarning(
                    SERVICE_NAME,
                    "LLM_FALLBACK_USED",
                    "LLM unavailable or returned invalid itinerary; composed deterministically from grounded POIs.",
                    true
            ));
        }

        return new ItineraryResponse(
                tripId,
                false,
                null,
                request.origin(),
                request.destination(),
                request.date(),
                request.destinationTimezone(),
                request.countryCode(),
                request.travelMode(),
                request.targetLang(),
                request.budgetEur(),
                totalCost,
                generationMode,
                summary,
                weatherAdvisory,
                bikeAdvisory,
                request.transit(),
                request.weather(),
                null,
                places,
                items,
                status,
                warnings,
                createdAt
        );
    }

    public ItineraryResponse save(SaveItineraryRequest request) {
        UUID tripId = UUID.randomUUID();
        Instant createdAt = Instant.now();
        List<PlaceCandidate> places = request.places() != null ? request.places() : List.of();
        List<ItineraryItem> items = request.items() != null ? request.items() : List.of();
        List<ServiceWarning> warnings = request.warnings() != null ? request.warnings() : List.of();
        ServiceStatus status = request.status() != null
                ? request.status()
                : (warnings.isEmpty() ? ServiceStatus.COMPLETE : ServiceStatus.PARTIAL);

        DataIntegrityViolationException lastConflict = null;
        for (int attempt = 0; attempt < MAX_SHORT_CODE_ATTEMPTS; attempt++) {
            String shortCode = generateUniqueShortCode();
            ItineraryResponse response = new ItineraryResponse(
                    tripId,
                    true,
                    shortCode,
                    request.origin(),
                    request.destination(),
                    request.date(),
                    request.destinationTimezone(),
                    request.countryCode(),
                    request.travelMode(),
                    request.targetLang(),
                    request.budgetEur(),
                    request.totalEstimatedCostEur(),
                    request.generationMode(),
                    request.summary(),
                    request.weatherAdvisory(),
                    request.bikeAdvisory(),
                    request.transit(),
                    request.weather(),
                    request.holiday(),
                    places,
                    items,
                    status,
                    warnings,
                    createdAt
            );
            try {
                itineraryRepository.save(toEntity(response));
                return response;
            } catch (DataIntegrityViolationException ex) {
                lastConflict = ex;
                log.warn("Short code collision for '{}' on attempt {}; retrying", shortCode, attempt + 1);
            }
        }
        throw new IllegalStateException("Failed to generate unique short code after " + MAX_SHORT_CODE_ATTEMPTS + " attempts", lastConflict);
    }

    public ItineraryResponse getByTripId(UUID tripId) {
        ItineraryEntity entity = itineraryRepository.findById(tripId)
                .orElseThrow(() -> new ItineraryNotFoundException(tripId));
        return toResponse(entity);
    }

    public ItineraryResponse getByShortCode(String rawShortCode) {
        String normalized = rawShortCode == null ? "" : rawShortCode.trim().toUpperCase(Locale.ROOT);
        ItineraryEntity entity = itineraryRepository.findByShortCode(normalized)
                .orElseThrow(() -> new ItineraryNotFoundException(normalized));
        return toResponse(entity);
    }

    public void deleteByTripId(UUID tripId) {
        ItineraryEntity entity = itineraryRepository.findById(tripId)
                .orElseThrow(() -> new ItineraryNotFoundException(tripId));
        itineraryRepository.delete(entity);
    }

    private String generateUniqueShortCode() {
        for (int i = 0; i < MAX_SHORT_CODE_ATTEMPTS; i++) {
            String candidate = shortCodeGenerator.generate();
            if (!itineraryRepository.existsByShortCode(candidate)) {
                return candidate;
            }
        }
        return shortCodeGenerator.generate();
    }

    private Optional<LlmDraft> tryComposeWithLlm(ComposeItineraryRequest request, List<PlaceCandidate> places) {
        Map<String, PlaceCandidate> aliasToPlace = new LinkedHashMap<>();
        Map<String, String> realIdToAlias = new HashMap<>();
        for (int i = 0; i < places.size(); i++) {
            String alias = "P" + (i + 1);
            PlaceCandidate candidate = places.get(i);
            aliasToPlace.put(alias, candidate);
            realIdToAlias.put(candidate.id(), alias);
        }

        DeterministicItineraryFallback.EffectiveWindow effectiveWindow =
                DeterministicItineraryFallback.resolveEffectiveWindow(request);
        String systemPrompt = """
                You are TripPulse Itinerary Composer. Return ONLY valid JSON with fields:
                {"summary": string, "weatherAdvisory": string|null, "bikeAdvisory": string|null,
                 "items": [{"placeId": string, "title": string, "category": "MUSEUM|SIGHT|RESTAURANT|CAFE",
                 "startTime": "HH:mm", "endTime": "HH:mm", "estimatedCostEur": number, "indoor": boolean, "rationale": string}]}
                Rules:
                1. Use ONLY the short placeId values (P1, P2, ...) from candidates.
                2. Main purpose is travel sightseeing: schedule 3-4 SIGHT and MUSEUM stops first, with at most 1 RESTAURANT (lunch) and at most 1 CAFE (short break) — NEVER fill the day with multiple cafés, even when raining.
                3. Total estimatedCostEur of all items MUST be <= budgetEur.
                4. Every startTime/endTime must start at or after effectiveStartTime and end at or before effectiveEndTime with startTime < endTime.
                5. If weather.indoorRecommended is true, prefer indoor museums/landmarks and provide a concise weatherAdvisory, while keeping sights & museums as the core stops.
                6. If travelMode is BIKE_TRANSIT and rain > 60%, provide bikeAdvisory.
                7. Include all pinnedAliases if provided, and respect customInstruction if provided.
                8. Never output raw enum codes like WALK_TRANSIT, BIKE_TRANSIT, or CAR_TRANSIT in text; use natural language ('on foot', 'by bike', 'by car').
                """;
        String userPrompt = buildUserPrompt(request, aliasToPlace, realIdToAlias, effectiveWindow);
        Optional<String> rawJson;
        try {
            rawJson = llmClient.completeJson(systemPrompt, userPrompt);
        } catch (RuntimeException ex) {
            log.warn("LLM completion failed; falling back to deterministic itinerary: {}", ex.getMessage());
            return Optional.empty();
        }
        if (rawJson.isEmpty()) {
            return Optional.empty();
        }
        return parseAndValidateLlmDraft(rawJson.get(), request, aliasToPlace);
    }

    private String buildUserPrompt(
            ComposeItineraryRequest request,
            Map<String, PlaceCandidate> aliasToPlace,
            Map<String, String> realIdToAlias,
            DeterministicItineraryFallback.EffectiveWindow effectiveWindow
    ) {
        List<Map<String, Object>> candidates = new ArrayList<>();
        for (Map.Entry<String, PlaceCandidate> entry : aliasToPlace.entrySet()) {
            PlaceCandidate p = entry.getValue();
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("placeId", entry.getKey());
            c.put("name", p.name());
            c.put("category", p.category());
            c.put("indoor", p.indoor());
            c.put("distanceMeters", p.distanceMeters());
            if (p.cuisine() != null) {
                c.put("cuisine", p.cuisine());
            }
            if (p.openingHours() != null) {
                c.put("openingHours", p.openingHours());
            }
            if (p.summary() != null && !p.summary().isBlank()) {
                c.put("summary", p.summary());
            }
            candidates.add(c);
        }

        List<String> pinnedAliases = new ArrayList<>();
        if (request.pinnedPlaceIds() != null) {
            for (String pinnedId : request.pinnedPlaceIds()) {
                String alias = realIdToAlias.get(pinnedId);
                if (alias != null) {
                    pinnedAliases.add(alias);
                }
            }
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("origin", request.origin());
        payload.put("destination", request.destination());
        payload.put("date", request.date());
        payload.put("effectiveStartTime", effectiveWindow.start().format(HH_MM));
        payload.put("effectiveEndTime", effectiveWindow.end().format(HH_MM));
        payload.put("budgetEur", request.budgetEur());
        payload.put("travelMode", request.travelMode());
        payload.put("weather", request.weather());
        if (request.customInstruction() != null && !request.customInstruction().isBlank()) {
            payload.put("customInstruction", request.customInstruction().trim());
        }
        if (!pinnedAliases.isEmpty()) {
            payload.put("pinnedAliases", pinnedAliases);
        }
        payload.put("candidates", candidates);

        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            return "Destination: " + request.destination()
                    + ", window: " + effectiveWindow.start().format(HH_MM) + "-" + effectiveWindow.end().format(HH_MM)
                    + ", budgetEur: " + request.budgetEur()
                    + ", candidates: " + candidates.size();
        }
    }

    private Optional<LlmDraft> parseAndValidateLlmDraft(
            String rawJson,
            ComposeItineraryRequest request,
            Map<String, PlaceCandidate> aliasToPlace
    ) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode itemsNode = root.path("items");
            if (!itemsNode.isArray() || itemsNode.isEmpty()) {
                return Optional.empty();
            }

            DeterministicItineraryFallback.EffectiveWindow effectiveWindow =
                    DeterministicItineraryFallback.resolveEffectiveWindow(request);
            LocalTime windowStart = effectiveWindow.start();
            LocalTime windowEnd = effectiveWindow.end();
            List<PlaceCandidate> places = request.places() != null ? request.places() : List.of();
            Set<String> allowedPlaceIds = places.stream()
                    .map(PlaceCandidate::id)
                    .collect(Collectors.toSet());
            Map<String, List<PlaceCandidate>> placesByLowerName = places.stream()
                    .filter(p -> p.name() != null && !p.name().isBlank())
                    .collect(Collectors.groupingBy(p -> p.name().trim().toLowerCase(Locale.ROOT)));
            List<ItineraryItem> items = new ArrayList<>();
            double totalCost = 0.0;

            for (JsonNode node : itemsNode) {
                String rawPlaceId = node.path("placeId").asText("").trim();
                String title = node.path("title").asText("");
                String startStr = node.path("startTime").asText("");
                String endStr = node.path("endTime").asText("");
                double cost = node.path("estimatedCostEur").asDouble(-1.0);
                boolean indoor = node.path("indoor").asBoolean(false);
                String rationale = node.path("rationale").isNull() ? null : node.path("rationale").asText(null);
                PlaceCategory category = parseCategory(node.path("category").asText("SIGHT"));

                if (rawPlaceId.isBlank() || title.isBlank() || cost < 0.0) {
                    return Optional.empty();
                }

                String resolvedPlaceId = rawPlaceId;
                if (!allowedPlaceIds.isEmpty()) {
                    PlaceCandidate aliasMatch = aliasToPlace.get(rawPlaceId);
                    if (aliasMatch != null) {
                        resolvedPlaceId = aliasMatch.id();
                    } else if (allowedPlaceIds.contains(rawPlaceId)) {
                        resolvedPlaceId = rawPlaceId;
                    } else {
                        List<PlaceCandidate> titleMatches = placesByLowerName.get(title.trim().toLowerCase(Locale.ROOT));
                        if (titleMatches != null && titleMatches.size() == 1) {
                            resolvedPlaceId = titleMatches.get(0).id();
                        } else {
                            log.warn("LLM invented unknown placeId '{}'; falling back to deterministic itinerary", rawPlaceId);
                            return Optional.empty();
                        }
                    }
                }
                LocalTime itemStart = LocalTime.parse(startStr, HH_MM);
                LocalTime itemEnd = LocalTime.parse(endStr, HH_MM);
                if (!itemEnd.isAfter(itemStart) || itemStart.isBefore(windowStart) || itemEnd.isAfter(windowEnd)) {
                    return Optional.empty();
                }

                totalCost += cost;
                items.add(new ItineraryItem(resolvedPlaceId, title, category, startStr, endStr, cost, indoor, rationale));
            }

            if (request.pinnedPlaceIds() != null && !request.pinnedPlaceIds().isEmpty()) {
                Set<String> returnedPlaceIds = items.stream()
                        .map(ItineraryItem::placeId)
                        .collect(Collectors.toSet());
                for (String pinnedId : request.pinnedPlaceIds()) {
                    if (allowedPlaceIds.contains(pinnedId) && !returnedPlaceIds.contains(pinnedId)) {
                        log.warn("LLM dropped pinned placeId '{}'; falling back to deterministic itinerary", pinnedId);
                        return Optional.empty();
                    }
                }
            }

            if (totalCost > request.budgetEur() + 1e-6) {
                log.warn("LLM itinerary exceeded budget ({} > {}); falling back", totalCost, request.budgetEur());
                return Optional.empty();
            }

            String summary = root.path("summary").isNull() ? null : root.path("summary").asText(null);
            String weatherAdvisory = root.path("weatherAdvisory").isNull() ? null : root.path("weatherAdvisory").asText(null);
            String bikeAdvisory = root.path("bikeAdvisory").isNull() ? null : root.path("bikeAdvisory").asText(null);
            double roundedCost = Math.round(totalCost * 100.0) / 100.0;
            return Optional.of(new LlmDraft(summary, weatherAdvisory, bikeAdvisory, items, roundedCost));
        } catch (JsonProcessingException | DateTimeParseException ex) {
            log.warn("Failed to parse LLM itinerary JSON: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private PlaceCategory parseCategory(String raw) {
        try {
            return PlaceCategory.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return PlaceCategory.SIGHT;
        }
    }

    private ItineraryEntity toEntity(ItineraryResponse r) {
        ItineraryEntity entity = new ItineraryEntity();
        entity.setTripId(r.tripId());
        entity.setShortCode(r.shortCode());
        entity.setOrigin(r.origin());
        entity.setDestination(r.destination());
        entity.setTripDate(r.date());
        entity.setDestinationTimezone(r.destinationTimezone());
        entity.setCountryCode(r.countryCode());
        entity.setTravelMode(r.travelMode().name());
        entity.setTargetLang(r.targetLang());
        entity.setBudgetEur(r.budgetEur());
        entity.setTotalEstimatedCostEur(r.totalEstimatedCostEur());
        entity.setGenerationMode(r.generationMode().name());
        entity.setSummary(r.summary());
        entity.setWeatherAdvisory(r.weatherAdvisory());
        entity.setBikeAdvisory(r.bikeAdvisory());
        entity.setTransitJson(r.transit() != null ? writeJson(r.transit()) : null);
        entity.setWeatherJson(r.weather() != null ? writeJson(r.weather()) : null);
        entity.setHolidayJson(r.holiday() != null ? writeJson(r.holiday()) : null);
        entity.setPlacesJson(writeJson(r.places()));
        entity.setItemsJson(writeJson(r.items()));
        entity.setStatus(r.status().name());
        entity.setWarningsJson(writeJson(r.warnings()));
        entity.setCreatedAt(r.createdAt());
        return entity;
    }

    private ItineraryResponse toResponse(ItineraryEntity e) {
        TransitSnapshot transit = e.getTransitJson() != null
                ? readJson(e.getTransitJson(), new TypeReference<>() {})
                : null;
        WeatherSnapshot weather = e.getWeatherJson() != null
                ? readJson(e.getWeatherJson(), new TypeReference<>() {})
                : null;
        HolidayInfo holiday = e.getHolidayJson() != null
                ? readJson(e.getHolidayJson(), new TypeReference<>() {})
                : null;
        List<PlaceCandidate> places = readJson(e.getPlacesJson(), new TypeReference<>() {});
        List<ItineraryItem> items = readJson(e.getItemsJson(), new TypeReference<>() {});
        List<ServiceWarning> warnings = readJson(e.getWarningsJson(), new TypeReference<>() {});

        return new ItineraryResponse(
                e.getTripId(),
                true,
                e.getShortCode(),
                e.getOrigin(),
                e.getDestination(),
                e.getTripDate(),
                e.getDestinationTimezone(),
                e.getCountryCode(),
                TravelMode.valueOf(e.getTravelMode()),
                e.getTargetLang(),
                e.getBudgetEur(),
                e.getTotalEstimatedCostEur(),
                GenerationMode.valueOf(e.getGenerationMode()),
                e.getSummary(),
                e.getWeatherAdvisory(),
                e.getBikeAdvisory(),
                transit,
                weather,
                holiday,
                places,
                items,
                ServiceStatus.valueOf(e.getStatus()),
                warnings,
                e.getCreatedAt()
        );
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize itinerary JSON column", ex);
        }
    }

    private <T> T readJson(String json, TypeReference<T> typeRef) {
        try {
            return objectMapper.readValue(json, typeRef);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize itinerary JSON column", ex);
        }
    }

    private record LlmDraft(
            String summary,
            String weatherAdvisory,
            String bikeAdvisory,
            List<ItineraryItem> items,
            double totalEstimatedCostEur
    ) {
    }
}
