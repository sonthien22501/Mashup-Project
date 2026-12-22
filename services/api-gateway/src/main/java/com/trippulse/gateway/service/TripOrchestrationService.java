package com.trippulse.gateway.service;

import com.trippulse.gateway.client.ContextGatewayClient;
import com.trippulse.gateway.client.ItineraryGatewayClient;
import com.trippulse.gateway.client.MobilityGatewayClient;
import com.trippulse.gateway.dto.DownstreamDtos;
import com.trippulse.gateway.dto.HolidayInfo;
import com.trippulse.gateway.dto.ItinerarySummary;
import com.trippulse.gateway.dto.JourneySummary;
import com.trippulse.gateway.dto.Place;
import com.trippulse.gateway.dto.PlaceSource;
import com.trippulse.gateway.dto.RefineTripRequest;
import com.trippulse.gateway.dto.SaveTripRequest;
import com.trippulse.gateway.dto.ServiceStatus;
import com.trippulse.gateway.dto.ServiceWarning;
import com.trippulse.gateway.dto.SpotStoryResponse;
import com.trippulse.gateway.dto.Station;
import com.trippulse.gateway.dto.StationSearchResponse;
import com.trippulse.gateway.dto.TransitFilter;
import com.trippulse.gateway.dto.TravelMode;
import com.trippulse.gateway.dto.TripPlanRequest;
import com.trippulse.gateway.dto.TripPlanResponse;
import com.trippulse.gateway.dto.WeatherSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Service
public class TripOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(TripOrchestrationService.class);

    private final MobilityGatewayClient mobilityClient;
    private final ContextGatewayClient contextClient;
    private final ItineraryGatewayClient itineraryClient;
    private final Executor tripFanoutExecutor;

    public TripOrchestrationService(
            MobilityGatewayClient mobilityClient,
            ContextGatewayClient contextClient,
            ItineraryGatewayClient itineraryClient,
            @Qualifier("tripFanoutExecutor") Executor tripFanoutExecutor
    ) {
        this.mobilityClient = mobilityClient;
        this.contextClient = contextClient;
        this.itineraryClient = itineraryClient;
        this.tripFanoutExecutor = tripFanoutExecutor;
    }

    public TripPlanResponse planTrip(TripPlanRequest request, String correlationId) {
        TravelMode travelMode = request.resolvedTravelMode();
        TransitFilter transitFilter = request.resolvedTransitFilter();
        String targetLang = request.resolvedTargetLang();

        CompletableFuture<BranchResult<DownstreamDtos.MobilityJourneyResponse>> mobilityFuture =
                CompletableFuture.supplyAsync(() -> {
                    try {
                        DownstreamDtos.MobilityJourneyResponse resp = mobilityClient.getJourneys(
                                request.origin(),
                                request.destination(),
                                request.date(),
                                request.startTime(),
                                request.endTime(),
                                travelMode,
                                transitFilter,
                                request.originLat(),
                                request.originLon(),
                                request.destinationLat(),
                                request.destinationLon(),
                                correlationId
                        );
                        return new BranchResult<>(resp, null);
                    } catch (Exception ex) {
                        log.warn("[{}] mobility-service failed during fan-out: {}", correlationId, ex.getMessage());
                        return new BranchResult<>(null, new ServiceWarning(
                                "mobility-service",
                                "MOBILITY_UNAVAILABLE",
                                "Mobility service unavailable; trip planned without live transit.",
                                true
                        ));
                    }
                }, tripFanoutExecutor);

        CompletableFuture<BranchResult<DownstreamDtos.ContextEnrichmentResponse>> contextFuture =
                CompletableFuture.supplyAsync(() -> {
                    try {
                        DownstreamDtos.ContextEnrichmentResponse resp = contextClient.getEnrichment(
                                request.destination(),
                                request.date(),
                                travelMode,
                                targetLang,
                                request.destinationLat(),
                                request.destinationLon(),
                                request.destinationCountryCode(),
                                request.destinationTimezone(),
                                correlationId
                        );
                        return new BranchResult<>(resp, null);
                    } catch (Exception ex) {
                        log.warn("[{}] context-service failed during fan-out: {}", correlationId, ex.getMessage());
                        return new BranchResult<>(null, new ServiceWarning(
                                "context-service",
                                "CONTEXT_UNAVAILABLE",
                                "Context service unavailable; trip planned with degraded weather and POI context.",
                                true
                        ));
                    }
                }, tripFanoutExecutor);

        CompletableFuture.allOf(mobilityFuture, contextFuture).join();
        BranchResult<DownstreamDtos.MobilityJourneyResponse> mobilityResult = mobilityFuture.join();
        BranchResult<DownstreamDtos.ContextEnrichmentResponse> contextResult = contextFuture.join();

        DownstreamDtos.MobilityJourneyResponse mobility = mobilityResult.value();
        if (contextResult.value() == null
                && (request.destinationLat() == null || request.destinationLon() == null)
                && mobility != null
                && mobility.destinationStation() != null) {
            Station dest = mobility.destinationStation();
            try {
                DownstreamDtos.ContextEnrichmentResponse retried = contextClient.getEnrichment(
                        request.destination(),
                        request.date(),
                        travelMode,
                        targetLang,
                        dest.lat(),
                        dest.lon(),
                        dest.countryCode(),
                        dest.timezone(),
                        correlationId
                );
                if (retried != null) {
                    contextResult = new BranchResult<>(retried, null);
                }
            } catch (Exception ex) {
                log.warn("[{}] context-service coordinate retry failed for {} ({}, {}): {}",
                        correlationId, request.destination(), dest.lat(), dest.lon(), ex.getMessage());
            }
        }

        List<ServiceWarning> warnings = new ArrayList<>();
        boolean allComplete = true;

        if (mobilityResult.warning() != null) {
            warnings.add(mobilityResult.warning());
            allComplete = false;
        } else if (mobility != null) {
            if (mobility.warnings() != null) {
                warnings.addAll(mobility.warnings());
            }
            if (mobility.status() != ServiceStatus.COMPLETE) {
                allComplete = false;
            }
        }

        DownstreamDtos.ContextEnrichmentResponse context = contextResult.value();
        if (contextResult.warning() != null) {
            warnings.add(contextResult.warning());
            allComplete = false;
        } else if (context != null) {
            if (context.warnings() != null) {
                warnings.addAll(context.warnings());
            }
            if (context.status() != ServiceStatus.COMPLETE) {
                allComplete = false;
            }
        }

        String destinationTimezone = resolveTimezone(context, mobility);
        String countryCode = resolveCountryCode(context, mobility);

        JourneySummary transit = mobility == null ? null : new JourneySummary(
                mobility.originStation(),
                mobility.destinationStation(),
                mobility.outbound(),
                mobility.returnJourney(),
                mobility.advisories() != null ? mobility.advisories() : List.of()
        );

        WeatherSummary weather = context != null ? context.weather() : null;
        HolidayInfo holiday = context != null ? context.holiday() : null;
        List<Place> places = (context != null && context.places() != null) ? context.places() : List.of();

        DownstreamDtos.WeatherSnapshot weatherSnapshot = toWeatherSnapshot(weather);
        List<DownstreamDtos.PlaceCandidate> candidates = places.stream()
                .map(this::toPlaceCandidate)
                .toList();

        DownstreamDtos.ComposeItineraryRequest composeReq = new DownstreamDtos.ComposeItineraryRequest(
                request.origin(),
                request.destination(),
                request.date(),
                destinationTimezone,
                countryCode,
                request.startTime(),
                request.endTime(),
                travelMode,
                targetLang,
                request.budgetEur(),
                request.interests() != null ? request.interests() : List.of(),
                transit,
                weatherSnapshot,
                candidates
        );

        DownstreamDtos.ItineraryServiceResponse itineraryResp = itineraryClient.compose(composeReq, correlationId);
        if (itineraryResp.warnings() != null) {
            warnings.addAll(itineraryResp.warnings());
        }
        if (itineraryResp.status() != ServiceStatus.COMPLETE) {
            allComplete = false;
        }

        ServiceStatus aggregateStatus = (warnings.isEmpty() && allComplete)
                ? ServiceStatus.COMPLETE
                : ServiceStatus.PARTIAL;

        ItinerarySummary itinerarySummary = new ItinerarySummary(
                itineraryResp.budgetEur(),
                itineraryResp.totalEstimatedCostEur(),
                itineraryResp.generationMode(),
                itineraryResp.summary(),
                itineraryResp.weatherAdvisory(),
                itineraryResp.bikeAdvisory(),
                itineraryResp.items() != null ? itineraryResp.items() : List.of()
        );

        return new TripPlanResponse(
                itineraryResp.tripId(),
                itineraryResp.saved(),
                itineraryResp.shortCode(),
                itineraryResp.origin(),
                itineraryResp.destination(),
                itineraryResp.date(),
                aggregateStatus,
                correlationId,
                destinationTimezone,
                countryCode,
                travelMode,
                transitFilter,
                targetLang,
                transit,
                weather,
                holiday,
                places,
                itinerarySummary,
                warnings,
                itineraryResp.createdAt()
        );
    }

    public TripPlanResponse refineTrip(RefineTripRequest request, String correlationId) {
        TransitFilter transitFilter = request.resolvedTransitFilter();
        List<Place> places = request.places() != null ? request.places() : List.of();
        DownstreamDtos.WeatherSnapshot weatherSnapshot = toWeatherSnapshot(request.weather());
        List<DownstreamDtos.PlaceCandidate> candidates = places.stream()
                .map(this::toPlaceCandidate)
                .toList();

        DownstreamDtos.ComposeItineraryRequest composeReq = new DownstreamDtos.ComposeItineraryRequest(
                request.origin(),
                request.destination(),
                request.date(),
                request.destinationTimezone(),
                request.countryCode(),
                request.startTime(),
                request.endTime(),
                request.travelMode(),
                request.targetLang(),
                request.budgetEur(),
                List.of(),
                request.transit(),
                weatherSnapshot,
                candidates,
                request.customInstruction(),
                request.pinnedPlaceIds()
        );

        DownstreamDtos.ItineraryServiceResponse itineraryResp = itineraryClient.compose(composeReq, correlationId);
        List<ServiceWarning> warnings = itineraryResp.warnings() != null ? itineraryResp.warnings() : List.of();
        ServiceStatus aggregateStatus = (warnings.isEmpty() && itineraryResp.status() == ServiceStatus.COMPLETE)
                ? ServiceStatus.COMPLETE
                : ServiceStatus.PARTIAL;

        ItinerarySummary itinerarySummary = new ItinerarySummary(
                itineraryResp.budgetEur(),
                itineraryResp.totalEstimatedCostEur(),
                itineraryResp.generationMode(),
                itineraryResp.summary(),
                itineraryResp.weatherAdvisory(),
                itineraryResp.bikeAdvisory(),
                itineraryResp.items() != null ? itineraryResp.items() : List.of()
        );

        return new TripPlanResponse(
                itineraryResp.tripId(),
                itineraryResp.saved(),
                itineraryResp.shortCode(),
                itineraryResp.origin(),
                itineraryResp.destination(),
                itineraryResp.date(),
                aggregateStatus,
                correlationId,
                request.destinationTimezone(),
                request.countryCode(),
                request.travelMode(),
                transitFilter,
                request.targetLang(),
                request.transit(),
                request.weather(),
                request.holiday(),
                places,
                itinerarySummary,
                warnings,
                itineraryResp.createdAt()
        );
    }

    public TripPlanResponse saveTrip(SaveTripRequest request, String correlationId) {
        DownstreamDtos.WeatherSnapshot weatherSnapshot = toWeatherSnapshot(request.weather());
        List<DownstreamDtos.PlaceCandidate> candidates = request.places() == null
                ? List.of()
                : request.places().stream().map(this::toPlaceCandidate).toList();

        ItinerarySummary itinerary = request.itinerary();
        DownstreamDtos.SaveItineraryRequest saveReq = new DownstreamDtos.SaveItineraryRequest(
                request.origin(),
                request.destination(),
                request.date(),
                request.destinationTimezone(),
                request.countryCode(),
                request.travelMode(),
                request.targetLang(),
                itinerary.budgetEur(),
                itinerary.totalEstimatedCostEur(),
                itinerary.generationMode(),
                itinerary.summary(),
                itinerary.weatherAdvisory(),
                itinerary.bikeAdvisory(),
                request.transit(),
                weatherSnapshot,
                request.holiday(),
                candidates,
                itinerary.items() != null ? itinerary.items() : List.of(),
                request.status(),
                request.warnings() != null ? request.warnings() : List.of()
        );

        DownstreamDtos.ItineraryServiceResponse saved = itineraryClient.save(saveReq, correlationId);
        return toTripPlanResponse(saved, correlationId);
    }

    public TripPlanResponse getTripById(UUID tripId, String correlationId) {
        DownstreamDtos.ItineraryServiceResponse stored = itineraryClient.getById(tripId, correlationId);
        return toTripPlanResponse(stored, correlationId);
    }

    public TripPlanResponse getTripByCode(String shortCode, String correlationId) {
        DownstreamDtos.ItineraryServiceResponse stored = itineraryClient.getByShortCode(shortCode, correlationId);
        return toTripPlanResponse(stored, correlationId);
    }

    public void deleteTrip(UUID tripId, String correlationId) {
        itineraryClient.deleteById(tripId, correlationId);
    }

    private TripPlanResponse toTripPlanResponse(
            DownstreamDtos.ItineraryServiceResponse stored,
            String correlationId
    ) {
        WeatherSummary weather = stored.weather() == null ? null : new WeatherSummary(
                stored.weather().timezone(),
                stored.weather().summary() != null ? stored.weather().summary() : "Weather snapshot",
                stored.weather().maxRainProbability(),
                stored.weather().avgTempC() != null ? stored.weather().avgTempC() : 0.0,
                stored.weather().indoorRecommended(),
                stored.weather().bikeRainAdvisory() != null
                        ? stored.weather().bikeRainAdvisory()
                        : stored.bikeAdvisory(),
                List.of()
        );

        List<Place> places = stored.places() == null ? List.of() : stored.places().stream()
                .map(c -> new Place(
                        c.id(),
                        c.name(),
                        c.category(),
                        c.lat(),
                        c.lon(),
                        c.distanceMeters() != null ? c.distanceMeters() : 0,
                        c.indoor(),
                        parsePlaceSource(c.source()),
                        c.wikiPageId(),
                        c.wikiLang(),
                        c.summary(),
                        c.thumbnailUrl(),
                        c.sourceUrl(),
                        null,
                        null,
                        null,
                        c.cuisine(),
                        c.openingHours(),
                        null,
                        c.address(),
                        c.phone(),
                        c.dietaryOptions(),
                        c.facilities()
                ))
                .toList();

        ItinerarySummary itinerarySummary = new ItinerarySummary(
                stored.budgetEur(),
                stored.totalEstimatedCostEur(),
                stored.generationMode(),
                stored.summary(),
                stored.weatherAdvisory(),
                stored.bikeAdvisory(),
                stored.items() != null ? stored.items() : List.of()
        );

        return new TripPlanResponse(
                stored.tripId(),
                stored.saved(),
                stored.shortCode(),
                stored.origin(),
                stored.destination(),
                stored.date(),
                stored.status(),
                correlationId,
                stored.destinationTimezone(),
                stored.countryCode(),
                stored.travelMode(),
                stored.targetLang(),
                stored.transit(),
                weather,
                stored.holiday(),
                places,
                itinerarySummary,
                stored.warnings() != null ? stored.warnings() : List.of(),
                stored.createdAt()
        );
    }

    private DownstreamDtos.WeatherSnapshot toWeatherSnapshot(WeatherSummary weather) {
        if (weather == null) {
            return null;
        }
        return new DownstreamDtos.WeatherSnapshot(
                weather.timezone(),
                weather.maxRainProbability(),
                weather.indoorRecommended(),
                weather.summary(),
                weather.avgTempC(),
                weather.bikeRainAdvisory()
        );
    }

    private DownstreamDtos.PlaceCandidate toPlaceCandidate(Place p) {
        return new DownstreamDtos.PlaceCandidate(
                p.id(),
                p.name(),
                p.category(),
                p.lat(),
                p.lon(),
                p.indoor(),
                p.summary(),
                null,
                p.distanceMeters(),
                p.source() != null ? p.source().name() : null,
                p.pageId(),
                p.wikiLang(),
                p.thumbnailUrl(),
                p.sourceUrl(),
                p.cuisine(),
                p.openingHours(),
                null,
                p.address(),
                p.phone(),
                p.dietaryOptions(),
                p.facilities()
        );
    }

    private PlaceSource parsePlaceSource(String raw) {
        if (raw == null || raw.isBlank()) {
            return PlaceSource.WIKIPEDIA;
        }
        try {
            return PlaceSource.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return PlaceSource.WIKIPEDIA;
        }
    }

    public StationSearchResponse searchStations(String query, int limit, String correlationId) {
        return mobilityClient.searchStations(query, limit, correlationId);
    }

    public SpotStoryResponse getSpotStory(
            long pageId,
            String wikiLang,
            String targetLang,
            String placeName,
            String correlationId
    ) {
        DownstreamDtos.SpotContextResponse spotContext =
                contextClient.getSpotContext(pageId, wikiLang, targetLang, correlationId);

        String title = (spotContext.title() != null && !spotContext.title().isBlank())
                ? spotContext.title()
                : (placeName != null && !placeName.isBlank() ? placeName : "Landmark " + pageId);

        DownstreamDtos.SpotStoryRequest storyReq = new DownstreamDtos.SpotStoryRequest(
                spotContext.pageId(),
                title,
                spotContext.wikiLang(),
                spotContext.targetLang(),
                spotContext.extract(),
                spotContext.thumbnailUrl(),
                spotContext.sourceUrl()
        );

        SpotStoryResponse storyResp = itineraryClient.generateSpotStory(storyReq, correlationId);

        List<ServiceWarning> mergedWarnings = new ArrayList<>();
        if (spotContext.warnings() != null) {
            mergedWarnings.addAll(spotContext.warnings());
        }
        if (storyResp.warnings() != null) {
            mergedWarnings.addAll(storyResp.warnings());
        }

        ServiceStatus mergedStatus = (spotContext.status() == ServiceStatus.COMPLETE
                && storyResp.status() == ServiceStatus.COMPLETE
                && mergedWarnings.isEmpty())
                ? ServiceStatus.COMPLETE
                : ServiceStatus.PARTIAL;

        return new SpotStoryResponse(
                storyResp.pageId(),
                storyResp.title(),
                storyResp.wikiLang(),
                storyResp.targetLang(),
                storyResp.thumbnailUrl(),
                storyResp.sourceUrl(),
                storyResp.whyFamous(),
                storyResp.historyHighlights(),
                storyResp.visitorTip(),
                storyResp.groundedSource(),
                storyResp.generationMode(),
                storyResp.fallbackUsed(),
                mergedStatus,
                mergedWarnings
        );
    }

    private String resolveTimezone(
            DownstreamDtos.ContextEnrichmentResponse context,
            DownstreamDtos.MobilityJourneyResponse mobility
    ) {
        if (context != null && context.location() != null && context.location().timezone() != null
                && !context.location().timezone().isBlank()) {
            return context.location().timezone();
        }
        if (mobility != null && mobility.destinationTimezone() != null && !mobility.destinationTimezone().isBlank()) {
            return mobility.destinationTimezone();
        }
        return "Europe/Berlin";
    }

    private String resolveCountryCode(
            DownstreamDtos.ContextEnrichmentResponse context,
            DownstreamDtos.MobilityJourneyResponse mobility
    ) {
        if (context != null && context.location() != null && context.location().countryCode() != null
                && !context.location().countryCode().isBlank()) {
            return context.location().countryCode();
        }
        if (mobility != null && mobility.destinationStation() != null
                && mobility.destinationStation().countryCode() != null
                && !mobility.destinationStation().countryCode().isBlank()) {
            return mobility.destinationStation().countryCode();
        }
        return "DE";
    }

    private record BranchResult<T>(T value, ServiceWarning warning) {
    }
}
