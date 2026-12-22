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
            TransitFilter transitFilter,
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
            HolidayInfo holiday,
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
            String summary,
            Double avgTempC,
            String bikeRainAdvisory
    ) {
        public WeatherSnapshot(
                String timezone,
                int maxRainProbability,
                boolean indoorRecommended,
                String summary
        ) {
            this(timezone, maxRainProbability, indoorRecommended, summary, null, null);
        }
    }

    public record PlaceCandidate(
            String id,
            String name,
            PlaceCategory category,
            double lat,
            double lon,
            boolean indoor,
            String summary,
            Double estimatedCostEur,
            Integer distanceMeters,
            String source,
            Long wikiPageId,
            String wikiLang,
            String thumbnailUrl,
            String sourceUrl,
            String cuisine,
            String openingHours,
            String website,
            String address,
            String phone,
            List<String> dietaryOptions,
            List<String> facilities
    ) {
        public PlaceCandidate(
                String id,
                String name,
                PlaceCategory category,
                double lat,
                double lon,
                boolean indoor,
                String summary,
                Double estimatedCostEur
        ) {
            this(id, name, category, lat, lon, indoor, summary, estimatedCostEur,
                    null, null, null, null, null, null, null, null, null,
                    null, null, null, null);
        }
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
            List<PlaceCandidate> places,
            String customInstruction,
            List<String> pinnedPlaceIds
    ) {
        public ComposeItineraryRequest(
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
            this(origin, destination, date, destinationTimezone, countryCode, startTime, endTime,
                    travelMode, targetLang, budgetEur, interests, transit, weather, places, null, null);
        }
    }

    public record SaveItineraryRequest(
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
            HolidayInfo holiday,
            List<PlaceCandidate> places,
            List<ItineraryItem> items,
            ServiceStatus status,
            List<ServiceWarning> warnings
    ) {
    }

    public record ItineraryServiceResponse(
            UUID tripId,
            boolean saved,
            String shortCode,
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
            HolidayInfo holiday,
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
