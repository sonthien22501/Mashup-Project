package com.trippulse.gateway.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class DownstreamDtos {

    private DownstreamDtos() {
    }

    public record MobilityJourneyResponse(
            Station originStation,
            Station destinationStation,
            String destinationTimezone,
            TravelMode travelMode,
            Journey outbound,
            Journey returnJourney,
            List<String> advisories,
            ServiceStatus status,
            List<ServiceWarning> warnings
    ) {
    }

    public record GeoLocation(
            String name,
            String countryCode,
            double lat,
            double lon,
            String timezone
    ) {
    }

    public record ContextEnrichmentResponse(
            GeoLocation location,
            WeatherSummary weather,
            List<Place> places,
            ServiceStatus status,
            List<ServiceWarning> warnings
    ) {
    }

    public record SpotContextResponse(
            long pageId,
            String title,
            String wikiLang,
            String targetLang,
            boolean hasTargetLangArticle,
            String extract,
            String thumbnailUrl,
            String sourceUrl,
            ServiceStatus status,
            List<ServiceWarning> warnings
    ) {
    }

    public record WeatherSnapshot(
            String timezone,
            int maxRainProbability,
            boolean indoorRecommended,
            String summary
    ) {
    }

    public record PlaceCandidate(
            String id,
            String name,
            PlaceCategory category,
            double lat,
            double lon,
            boolean indoor,
            String summary,
            Double estimatedCostEur
    ) {
    }

    public record ComposeItineraryRequest(
            String origin,
            String destination,
            LocalDate date,
            String destinationTimezone,
            String countryCode,
            String startTime,
            String endTime,
            TravelMode travelMode,
            String targetLang,
            double budgetEur,
            List<String> interests,
            JourneySummary transit,
            WeatherSnapshot weather,
            List<PlaceCandidate> places
    ) {
    }

    public record ItineraryServiceResponse(
            UUID tripId,
            String origin,
            String destination,
            LocalDate date,
            String destinationTimezone,
            String countryCode,
            TravelMode travelMode,
            String targetLang,
            double budgetEur,
            double totalEstimatedCostEur,
            GenerationMode generationMode,
            String summary,
            String weatherAdvisory,
            String bikeAdvisory,
            JourneySummary transit,
            WeatherSnapshot weather,
            List<PlaceCandidate> places,
            List<ItineraryItem> items,
            ServiceStatus status,
            List<ServiceWarning> warnings,
            Instant createdAt
    ) {
    }

    public record SpotStoryRequest(
            long pageId,
            String title,
            String wikiLang,
            String targetLang,
            String extract,
            String thumbnailUrl,
            String sourceUrl
    ) {
    }
}
