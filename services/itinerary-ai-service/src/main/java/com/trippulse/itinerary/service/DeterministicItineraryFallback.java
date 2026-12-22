package com.trippulse.itinerary.service;

import com.trippulse.itinerary.dto.ComposeItineraryRequest;
import com.trippulse.itinerary.dto.ItineraryItem;
import com.trippulse.itinerary.dto.PlaceCandidate;
import com.trippulse.itinerary.dto.PlaceCategory;
import com.trippulse.itinerary.dto.TransitSnapshot;
import com.trippulse.itinerary.dto.TravelMode;
import com.trippulse.itinerary.dto.WeatherSnapshot;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class DeterministicItineraryFallback {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final int MAX_ITEMS = 6;
    private static final int EXPLORE_TARGET = 4;
    private static final int EXPLORE_SLOT_MINUTES = 75;
    private static final int RESTAURANT_SLOT_MINUTES = 75;
    private static final int CAFE_SLOT_MINUTES = 45;
    private static final int BREAK_MINUTES = 15;
    private static final int TRANSIT_BUFFER_MINUTES = 15;
    private static final int MIN_EFFECTIVE_WINDOW_MINUTES = 60;

    public record EffectiveWindow(LocalTime start, LocalTime end) {
    }

    public record FallbackDraft(
            String summary,
            String weatherAdvisory,
            String bikeAdvisory,
            List<ItineraryItem> items,
            double totalEstimatedCostEur
    ) {
    }

    static EffectiveWindow resolveEffectiveWindow(ComposeItineraryRequest request) {
        LocalTime start = LocalTime.parse(request.startTime(), HH_MM);
        LocalTime end = LocalTime.parse(request.endTime(), HH_MM);
        if (!end.isAfter(start)) {
            end = start.plusHours(4);
        }

        TransitSnapshot transit = request.transit();
        if (transit != null) {
            ZoneId zoneId = resolveZone(request.destinationTimezone());
            if (transit.outbound() != null && transit.outbound().arrivalTime() != null) {
                LocalTime arrivalPlusBuffer = transit.outbound().arrivalTime()
                        .atZoneSameInstant(zoneId)
                        .toLocalTime()
                        .plusMinutes(TRANSIT_BUFFER_MINUTES);
                if (arrivalPlusBuffer.isAfter(start)
                        && Duration.between(arrivalPlusBuffer, end).toMinutes() >= MIN_EFFECTIVE_WINDOW_MINUTES) {
                    start = arrivalPlusBuffer;
                }
            }
            if (transit.returnJourney() != null && transit.returnJourney().departureTime() != null) {
                LocalTime departureMinusBuffer = transit.returnJourney().departureTime()
                        .atZoneSameInstant(zoneId)
                        .toLocalTime()
                        .minusMinutes(TRANSIT_BUFFER_MINUTES);
                if (departureMinusBuffer.isBefore(end)
                        && Duration.between(start, departureMinusBuffer).toMinutes() >= MIN_EFFECTIVE_WINDOW_MINUTES) {
                    end = departureMinusBuffer;
                }
            }
        }
        return new EffectiveWindow(start, end);
    }

    public FallbackDraft build(ComposeItineraryRequest request) {
        WeatherSnapshot weather = request.weather();
        boolean indoorPriority = weather != null && weather.indoorRecommended();
        double budget = request.budgetEur() != null ? request.budgetEur() : 0.0;

        EffectiveWindow window = resolveEffectiveWindow(request);
        LocalTime start = window.start();
        LocalTime end = window.end();

        List<PlaceCandidate> allPlaces = request.places() == null ? List.of() : request.places();
        Map<String, PlaceCandidate> placeById = new HashMap<>();
        for (PlaceCandidate place : allPlaces) {
            placeById.put(place.id(), place);
        }

        List<PlaceCandidate> pinned = new ArrayList<>();
        Set<String> pinnedIds = new HashSet<>();
        if (request.pinnedPlaceIds() != null) {
            for (String pinnedId : request.pinnedPlaceIds()) {
                PlaceCandidate match = placeById.get(pinnedId);
                if (match != null && pinnedIds.add(match.id())) {
                    pinned.add(match);
                }
            }
        }

        List<PlaceCandidate> explore = new ArrayList<>();
        List<PlaceCandidate> restaurants = new ArrayList<>();
        List<PlaceCandidate> cafes = new ArrayList<>();
        for (PlaceCandidate place : allPlaces) {
            if (pinnedIds.contains(place.id())) {
                continue;
            }
            PlaceCategory cat = place.category() != null ? place.category() : PlaceCategory.SIGHT;
            switch (cat) {
                case MUSEUM, SIGHT -> explore.add(place);
                case RESTAURANT -> restaurants.add(place);
                case CAFE -> cafes.add(place);
            }
        }

        Comparator<PlaceCandidate> exploreComparator = Comparator
                .comparing((PlaceCandidate p) -> indoorPriority && !p.indoor())
                .thenComparing((PlaceCandidate p) -> p.category() == PlaceCategory.MUSEUM ? 0 : 1)
                .thenComparing(p -> p.distanceMeters() != null ? p.distanceMeters() : Integer.MAX_VALUE)
                .thenComparingDouble(this::estimateCost);
        Comparator<PlaceCandidate> diningComparator = Comparator
                .comparing((PlaceCandidate p) -> indoorPriority && !p.indoor())
                .thenComparing(p -> p.distanceMeters() != null ? p.distanceMeters() : Integer.MAX_VALUE)
                .thenComparingDouble(this::estimateCost);

        explore.sort(exploreComparator);
        restaurants.sort(diningComparator);
        cafes.sort(diningComparator);

        List<PlaceCandidate> chosen = new ArrayList<>();
        double runningCost = 0.0;
        int exploreCount = 0;
        int restaurantCount = 0;
        int cafeCount = 0;

        for (PlaceCandidate place : pinned) {
            if (chosen.size() >= MAX_ITEMS) {
                break;
            }
            double cost = estimateCost(place);
            if (runningCost + cost > budget + 1e-6) {
                continue;
            }
            chosen.add(place);
            runningCost += cost;
            PlaceCategory cat = place.category() != null ? place.category() : PlaceCategory.SIGHT;
            if (cat == PlaceCategory.MUSEUM || cat == PlaceCategory.SIGHT) {
                exploreCount++;
            } else if (cat == PlaceCategory.RESTAURANT) {
                restaurantCount++;
            } else if (cat == PlaceCategory.CAFE) {
                cafeCount++;
            }
        }

        for (PlaceCandidate place : explore) {
            if (chosen.size() >= MAX_ITEMS || exploreCount >= EXPLORE_TARGET) {
                break;
            }
            double cost = estimateCost(place);
            if (runningCost + cost > budget + 1e-6) {
                continue;
            }
            chosen.add(place);
            runningCost += cost;
            exploreCount++;
        }

        if (restaurantCount < 1 && chosen.size() < MAX_ITEMS) {
            for (PlaceCandidate place : restaurants) {
                double cost = estimateCost(place);
                if (runningCost + cost > budget + 1e-6) {
                    continue;
                }
                chosen.add(place);
                runningCost += cost;
                restaurantCount++;
                break;
            }
        }

        if (cafeCount < 1 && chosen.size() < MAX_ITEMS) {
            for (PlaceCandidate place : cafes) {
                double cost = estimateCost(place);
                if (runningCost + cost > budget + 1e-6) {
                    continue;
                }
                chosen.add(place);
                runningCost += cost;
                cafeCount++;
                break;
            }
        }

        for (PlaceCandidate place : explore) {
            if (chosen.size() >= MAX_ITEMS) {
                break;
            }
            if (chosen.contains(place)) {
                continue;
            }
            double cost = estimateCost(place);
            if (runningCost + cost > budget + 1e-6) {
                continue;
            }
            chosen.add(place);
            runningCost += cost;
        }

        List<PlaceCandidate> ordered = orderForDayTrip(chosen);

        List<ItineraryItem> items = new ArrayList<>();
        double scheduledCost = 0.0;
        LocalTime cursor = start;

        for (PlaceCandidate place : ordered) {
            long remainingMinutes = Duration.between(cursor, end).toMinutes();
            PlaceCategory category = place.category() != null ? place.category() : PlaceCategory.SIGHT;
            int minSlot = category == PlaceCategory.CAFE ? 30 : 45;
            if (remainingMinutes < minSlot) {
                break;
            }
            int preferredSlot = switch (category) {
                case CAFE -> CAFE_SLOT_MINUTES;
                case RESTAURANT -> RESTAURANT_SLOT_MINUTES;
                case MUSEUM, SIGHT -> EXPLORE_SLOT_MINUTES;
            };
            int slotMinutes = (int) Math.min(preferredSlot, remainingMinutes);
            LocalTime itemEnd = cursor.plusMinutes(slotMinutes);
            double cost = estimateCost(place);

            String rationale = pinnedIds.contains(place.id())
                    ? "Pinned by traveler and scheduled within your time window."
                    : (indoorPriority && place.indoor()
                            ? "Indoor stop prioritized due to high rain probability."
                            : "Selected to balance sightseeing, museums, and dining within your budget.");

            items.add(new ItineraryItem(
                    place.id(),
                    place.name(),
                    category,
                    cursor.format(HH_MM),
                    itemEnd.format(HH_MM),
                    cost,
                    place.indoor(),
                    rationale
            ));
            scheduledCost += cost;
            cursor = itemEnd.plusMinutes(BREAK_MINUTES);
            if (!cursor.isBefore(end)) {
                break;
            }
        }

        String weatherAdvisory = indoorPriority
                ? String.format("High rain probability (%d%%); indoor stops prioritized.", weather.maxRainProbability())
                : null;

        String bikeAdvisory = (request.travelMode() == TravelMode.BIKE_TRANSIT
                && weather != null
                && weather.maxRainProbability() > 60)
                ? "Wet road conditions expected (>60% rain); pack rain gear and verify regional rail bike carriage capacity."
                : null;

        String summary = String.format(
                "Curated %s day trip in %s (%d stops, %.2f EUR / %.2f EUR budget).",
                indoorPriority ? "rain-resilient" : "balanced",
                request.destination(),
                items.size(),
                scheduledCost,
                budget
        );

        return new FallbackDraft(summary, weatherAdvisory, bikeAdvisory, items, roundTwoDecimals(scheduledCost));
    }

    private List<PlaceCandidate> orderForDayTrip(List<PlaceCandidate> chosen) {
        List<PlaceCandidate> exploreStops = new ArrayList<>();
        List<PlaceCandidate> restaurantStops = new ArrayList<>();
        List<PlaceCandidate> cafeStops = new ArrayList<>();
        for (PlaceCandidate place : chosen) {
            PlaceCategory cat = place.category() != null ? place.category() : PlaceCategory.SIGHT;
            switch (cat) {
                case MUSEUM, SIGHT -> exploreStops.add(place);
                case RESTAURANT -> restaurantStops.add(place);
                case CAFE -> cafeStops.add(place);
            }
        }

        List<PlaceCandidate> ordered = new ArrayList<>();
        int morningCount = Math.min(2, exploreStops.size());
        for (int i = 0; i < morningCount; i++) {
            ordered.add(exploreStops.get(i));
        }
        ordered.addAll(restaurantStops);
        for (int i = morningCount; i < exploreStops.size(); i++) {
            ordered.add(exploreStops.get(i));
        }
        ordered.addAll(cafeStops);
        return ordered;
    }

    private static ZoneId resolveZone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return ZoneId.of("Europe/Berlin");
        }
        try {
            return ZoneId.of(timezone.trim());
        } catch (DateTimeException ex) {
            return ZoneId.of("Europe/Berlin");
        }
    }

    private double estimateCost(PlaceCandidate place) {
        if (place.estimatedCostEur() != null && place.estimatedCostEur() >= 0.0) {
            return place.estimatedCostEur();
        }
        if (place.category() == null) {
            return 0.0;
        }
        return switch (place.category()) {
            case MUSEUM -> 8.0;
            case RESTAURANT -> 15.0;
            case CAFE -> 6.0;
            case SIGHT -> 0.0;
        };
    }

    private double roundTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
