package com.trippulse.itinerary.service;

import com.trippulse.itinerary.dto.ComposeItineraryRequest;
import com.trippulse.itinerary.dto.ItineraryItem;
import com.trippulse.itinerary.dto.PlaceCandidate;
import com.trippulse.itinerary.dto.PlaceCategory;
import com.trippulse.itinerary.dto.TravelMode;
import com.trippulse.itinerary.dto.WeatherSnapshot;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class DeterministicItineraryFallback {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final int MAX_ITEMS = 6;
    private static final int DEFAULT_SLOT_MINUTES = 75;
    private static final int BREAK_MINUTES = 15;

    public record FallbackDraft(
            String summary,
            String weatherAdvisory,
            String bikeAdvisory,
            List<ItineraryItem> items,
            double totalEstimatedCostEur
    ) {
    }

    public FallbackDraft build(ComposeItineraryRequest request) {
        WeatherSnapshot weather = request.weather();
        boolean indoorPriority = weather != null && weather.indoorRecommended();
        double budget = request.budgetEur() != null ? request.budgetEur() : 0.0;

        LocalTime start = LocalTime.parse(request.startTime(), HH_MM);
        LocalTime end = LocalTime.parse(request.endTime(), HH_MM);
        if (!end.isAfter(start)) {
            end = start.plusHours(4);
        }

        List<PlaceCandidate> sorted = new ArrayList<>(request.places() == null ? List.of() : request.places());
        if (indoorPriority) {
            sorted.sort(Comparator
                    .comparing((PlaceCandidate p) -> !p.indoor())
                    .thenComparingDouble(this::estimateCost));
        } else {
            sorted.sort(Comparator.comparingDouble(this::estimateCost));
        }

        List<ItineraryItem> items = new ArrayList<>();
        double runningCost = 0.0;
        LocalTime cursor = start;

        for (PlaceCandidate place : sorted) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            long remainingMinutes = Duration.between(cursor, end).toMinutes();
            if (remainingMinutes < 45) {
                break;
            }
            double cost = estimateCost(place);
            if (runningCost + cost > budget + 1e-6) {
                continue;
            }

            int slotMinutes = (int) Math.min(DEFAULT_SLOT_MINUTES, remainingMinutes);
            LocalTime itemEnd = cursor.plusMinutes(slotMinutes);

            String rationale = indoorPriority && place.indoor()
                    ? "Indoor stop prioritized due to high rain probability."
                    : "Selected within your time window and budget.";

            items.add(new ItineraryItem(
                    place.id(),
                    place.name(),
                    place.category() != null ? place.category() : PlaceCategory.SIGHT,
                    cursor.format(HH_MM),
                    itemEnd.format(HH_MM),
                    cost,
                    place.indoor(),
                    rationale
            ));
            runningCost += cost;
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
                "Deterministic %s day trip in %s (%d stops, %.2f EUR / %.2f EUR budget).",
                indoorPriority ? "rain-resilient" : "curated",
                request.destination(),
                items.size(),
                runningCost,
                budget
        );

        return new FallbackDraft(summary, weatherAdvisory, bikeAdvisory, items, roundTwoDecimals(runningCost));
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
