package com.trippulse.gateway.service;

import com.trippulse.gateway.client.ContextGatewayClient;
import com.trippulse.gateway.client.ItineraryGatewayClient;
import com.trippulse.gateway.client.MobilityGatewayClient;
import com.trippulse.gateway.dto.DownstreamDtos;
import com.trippulse.gateway.dto.GenerationMode;
import com.trippulse.gateway.dto.HolidayInfo;
import com.trippulse.gateway.dto.HourlyForecast;
import com.trippulse.gateway.dto.ItineraryItem;
import com.trippulse.gateway.dto.ItinerarySummary;
import com.trippulse.gateway.dto.Journey;
import com.trippulse.gateway.dto.Place;
import com.trippulse.gateway.dto.PlaceCategory;
import com.trippulse.gateway.dto.PlaceSource;
import com.trippulse.gateway.dto.RefineTripRequest;
import com.trippulse.gateway.dto.SaveTripRequest;
import com.trippulse.gateway.dto.ServiceStatus;
import com.trippulse.gateway.dto.ServiceWarning;
import com.trippulse.gateway.dto.SpotStoryResponse;
import com.trippulse.gateway.dto.Station;
import com.trippulse.gateway.dto.TransitFilter;
import com.trippulse.gateway.dto.TransitLeg;
import com.trippulse.gateway.dto.TransitLegMode;
import com.trippulse.gateway.dto.TravelMode;
import com.trippulse.gateway.dto.TripPlanRequest;
import com.trippulse.gateway.dto.TripPlanResponse;
import com.trippulse.gateway.dto.WeatherSummary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripOrchestrationServiceTest {

    @Mock
    private MobilityGatewayClient mobilityClient;

    @Mock
    private ContextGatewayClient contextClient;

    @Mock
    private ItineraryGatewayClient itineraryClient;

    private ExecutorService executor;
    private TripOrchestrationService orchestrationService;

    @BeforeEach
    void setUp() {
        executor = Executors.newFixedThreadPool(4);
        orchestrationService = new TripOrchestrationService(mobilityClient, contextClient, itineraryClient, executor);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void planTrip_bothDownstreamsSucceed_returnsCompleteTripAndForwardsCorrelationId() {
        String corrId = "corr-fanout-001";
        TripPlanRequest req = sampleRequest();
        DownstreamDtos.MobilityJourneyResponse mobility = sampleMobility();
        DownstreamDtos.ContextEnrichmentResponse context = sampleContext();
        DownstreamDtos.ItineraryServiceResponse itinerary = sampleItinerary(ServiceStatus.COMPLETE, List.of());

        when(mobilityClient.getJourneys("Hildesheim", "Goslar", LocalDate.of(2026, 12, 10),
                "08:00", "18:00", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY,
                null, null, null, null, corrId)).thenReturn(mobility);
        when(contextClient.getEnrichment("Goslar", LocalDate.of(2026, 12, 10),
                TravelMode.WALK_TRANSIT, "en", null, null, null, null, corrId)).thenReturn(context);
        when(itineraryClient.compose(any(), eq(corrId))).thenReturn(itinerary);

        TripPlanResponse response = orchestrationService.planTrip(req, corrId);

        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.transitFilter()).isEqualTo(TransitFilter.REGIONAL_ONLY);
        assertThat(response.saved()).isFalse();
        assertThat(response.shortCode()).isNull();
        assertThat(response.correlationId()).isEqualTo(corrId);
        assertThat(response.warnings()).isEmpty();
        assertThat(response.transit()).isNotNull();
        assertThat(response.weather()).isNotNull();
        assertThat(response.holiday()).isNotNull();
        assertThat(response.holiday().name()).isEqualTo("Christmas Day");
        assertThat(response.places()).hasSize(1);
        assertThat(response.places().get(0).address()).isEqualTo("Kaiserbleek 6, Goslar");
        assertThat(response.itinerary().items()).hasSize(1);

        verify(mobilityClient).getJourneys("Hildesheim", "Goslar", LocalDate.of(2026, 12, 10),
                "08:00", "18:00", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY,
                null, null, null, null, corrId);
        verify(contextClient).getEnrichment("Goslar", LocalDate.of(2026, 12, 10),
                TravelMode.WALK_TRANSIT, "en", null, null, null, null, corrId);
        verify(itineraryClient).compose(any(), eq(corrId));
    }

    @Test
    void planTrip_contextServiceDown_degradesToPartialWithWarning() {
        String corrId = "corr-ctx-down";
        TripPlanRequest req = sampleRequest();
        when(mobilityClient.getJourneys(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), eq(corrId)))
                .thenReturn(sampleMobility());
        when(contextClient.getEnrichment(any(), any(), any(), any(), any(), any(), any(), any(), eq(corrId)))
                .thenThrow(new RuntimeException("Connection refused: context-service"));
        when(itineraryClient.compose(any(), eq(corrId)))
                .thenReturn(sampleItinerary(ServiceStatus.COMPLETE, List.of()));

        TripPlanResponse response = orchestrationService.planTrip(req, corrId);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.correlationId()).isEqualTo(corrId);
        assertThat(response.transit()).isNotNull();
        assertThat(response.weather()).isNull();
        assertThat(response.places()).isEmpty();
        assertThat(response.warnings()).anyMatch(w ->
                "context-service".equals(w.service())
                        && "CONTEXT_UNAVAILABLE".equals(w.code())
                        && w.fallbackUsed());
    }

    @Test
    void planTrip_mobilityServiceDown_degradesToPartialWithWarning() {
        String corrId = "corr-mob-down";
        TripPlanRequest req = sampleRequest();
        when(mobilityClient.getJourneys(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), eq(corrId)))
                .thenThrow(new RuntimeException("503 Service Unavailable: mobility-service"));
        when(contextClient.getEnrichment(any(), any(), any(), any(), any(), any(), any(), any(), eq(corrId)))
                .thenReturn(sampleContext());
        when(itineraryClient.compose(any(), eq(corrId)))
                .thenReturn(sampleItinerary(ServiceStatus.COMPLETE, List.of()));

        TripPlanResponse response = orchestrationService.planTrip(req, corrId);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.correlationId()).isEqualTo(corrId);
        assertThat(response.transit()).isNull();
        assertThat(response.weather()).isNotNull();
        assertThat(response.places()).hasSize(1);
        assertThat(response.warnings()).anyMatch(w ->
                "mobility-service".equals(w.service())
                        && "MOBILITY_UNAVAILABLE".equals(w.code())
                        && w.fallbackUsed());
    }

    @Test
    void getSpotStory_orchestratesContextThenItineraryAndMergesWarnings() {
        String corrId = "corr-spot-1";
        ServiceWarning ctxWarn = new ServiceWarning("context-service", "NO_TARGET_LANG_LINK", "Using local extract", true);
        ServiceWarning aiWarn = new ServiceWarning("itinerary-ai-service", "SPOT_STORY_FALLBACK_USED", "Fallback used", true);

        DownstreamDtos.SpotContextResponse ctxResp = new DownstreamDtos.SpotContextResponse(
                3031865L,
                "Großes Heiliges Kreuz",
                "de",
                "en",
                false,
                "Das Große Heilige Kreuz wurde 1254 gegründet.",
                null,
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz",
                ServiceStatus.PARTIAL,
                List.of(ctxWarn)
        );
        SpotStoryResponse storyResp = new SpotStoryResponse(
                3031865L,
                "Großes Heiliges Kreuz",
                "de",
                "en",
                null,
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz",
                "Founded in 1254.",
                List.of("Medieval hospice"),
                null,
                "de.wikipedia.org",
                GenerationMode.DETERMINISTIC_FALLBACK,
                true,
                ServiceStatus.PARTIAL,
                List.of(aiWarn)
        );

        when(contextClient.getSpotContext(3031865L, "de", "en", corrId)).thenReturn(ctxResp);
        when(itineraryClient.generateSpotStory(any(), eq(corrId))).thenReturn(storyResp);

        SpotStoryResponse result = orchestrationService.getSpotStory(3031865L, "de", "en", null, corrId);

        assertThat(result.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings()).extracting(ServiceWarning::code)
                .containsExactly("NO_TARGET_LANG_LINK", "SPOT_STORY_FALLBACK_USED");
    }

    @Test
    void getTripById_mapsItineraryResponseLosslesslyToTripPlanResponse() {
        UUID tripId = UUID.randomUUID();
        String corrId = "corr-get-1";
        DownstreamDtos.ItineraryServiceResponse stored = sampleSavedItinerary("TP-7K4M2X");
        when(itineraryClient.getById(tripId, corrId)).thenReturn(stored);

        TripPlanResponse result = orchestrationService.getTripById(tripId, corrId);

        assertThat(result.tripId()).isEqualTo(stored.tripId());
        assertThat(result.saved()).isTrue();
        assertThat(result.shortCode()).isEqualTo("TP-7K4M2X");
        assertThat(result.correlationId()).isEqualTo(corrId);
        assertThat(result.destination()).isEqualTo("Goslar");
        assertThat(result.weather()).isNotNull();
        assertThat(result.weather().avgTempC()).isEqualTo(14.5);
        assertThat(result.weather().bikeRainAdvisory()).contains("on foot");
        assertThat(result.places()).hasSize(1);
        assertThat(result.places().get(0).source()).isEqualTo(PlaceSource.WIKIPEDIA);
        assertThat(result.places().get(0).pageId()).isEqualTo(3031865L);
        assertThat(result.places().get(0).wikiLang()).isEqualTo("de");
        assertThat(result.places().get(0).cuisine()).isEqualTo("german");
        assertThat(result.places().get(0).distanceMeters()).isEqualTo(400);
        assertThat(result.places().get(0).address()).isEqualTo("Kaiserbleek 6, Goslar");
        assertThat(result.places().get(0).phone()).isEqualTo("+49 5321 704358");
        assertThat(result.places().get(0).dietaryOptions()).containsExactly("Vegetarian");
        assertThat(result.places().get(0).facilities()).containsExactly("Wheelchair accessible");
        assertThat(result.holiday()).isNotNull();
        assertThat(result.holiday().name()).isEqualTo("Christmas Day");
    }

    @Test
    void saveTrip_forwardsRichMetadataAndReturnsSavedResponseWithShortCode() {
        String corrId = "corr-save-1";
        DownstreamDtos.ItineraryServiceResponse saved = sampleSavedItinerary("TP-7K4M2X");
        when(itineraryClient.save(any(), eq(corrId))).thenReturn(saved);

        HolidayInfo holiday = new HolidayInfo(
                LocalDate.of(2026, 12, 25), "Erster Weihnachtstag", "Christmas Day", "DE", true, null,
                "Public holiday in DE (Christmas Day / Erster Weihnachtstag)"
        );
        SaveTripRequest saveReq = new SaveTripRequest(
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 25),
                "Europe/Berlin",
                "DE",
                TravelMode.WALK_TRANSIT,
                "en",
                null,
                new WeatherSummary("Europe/Berlin", "Partly cloudy", 20, 14.5, false,
                        "High rain probability — consider going on foot.", List.of()),
                holiday,
                List.of(new Place(
                        "wiki-de-3031865", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM, 51.9028, 10.4256,
                        400, true, PlaceSource.WIKIPEDIA, 3031865L, "de", "Imperial palace",
                        "https://img/thumb.jpg", "https://de.wikipedia.org/wiki/Kaiserpfalz",
                        null, null, null, "german", "10:00-17:00", null,
                        "Kaiserbleek 6, Goslar", "+49 5321 704358",
                        List.of("Vegetarian"), List.of("Wheelchair accessible")
                )),
                new ItinerarySummary(45.0, 10.0, GenerationMode.LLM, "Great trip", null, null,
                        List.of(new ItineraryItem("wiki-de-3031865", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM,
                                "10:00", "11:30", 10.0, true, "Historic"))),
                ServiceStatus.COMPLETE,
                List.of()
        );

        TripPlanResponse result = orchestrationService.saveTrip(saveReq, corrId);

        assertThat(result.saved()).isTrue();
        assertThat(result.shortCode()).isEqualTo("TP-7K4M2X");
        assertThat(result.weather().avgTempC()).isEqualTo(14.5);
        assertThat(result.holiday()).isNotNull();
        assertThat(result.holiday().name()).isEqualTo("Christmas Day");
        assertThat(result.places().get(0).pageId()).isEqualTo(3031865L);
        assertThat(result.places().get(0).cuisine()).isEqualTo("german");
        assertThat(result.places().get(0).address()).isEqualTo("Kaiserbleek 6, Goslar");
        verify(itineraryClient).save(any(), eq(corrId));
    }

    @Test
    void getTripByCode_restoresWeatherAndPlaceMetadataLosslessly() {
        String corrId = "corr-code-1";
        DownstreamDtos.ItineraryServiceResponse stored = sampleSavedItinerary("TP-7K4M2X");
        when(itineraryClient.getByShortCode("TP-7K4M2X", corrId)).thenReturn(stored);

        TripPlanResponse result = orchestrationService.getTripByCode("TP-7K4M2X", corrId);

        assertThat(result.saved()).isTrue();
        assertThat(result.shortCode()).isEqualTo("TP-7K4M2X");
        assertThat(result.weather().avgTempC()).isEqualTo(14.5);
        assertThat(result.holiday()).isNotNull();
        assertThat(result.places().get(0).pageId()).isEqualTo(3031865L);
        assertThat(result.places().get(0).cuisine()).isEqualTo("german");
        assertThat(result.places().get(0).phone()).isEqualTo("+49 5321 704358");
    }

    @Test
    void deleteTrip_delegatesToItineraryClientWithCorrelationId() {
        UUID tripId = UUID.randomUUID();
        String corrId = "corr-del-1";

        orchestrationService.deleteTrip(tripId, corrId);

        verify(itineraryClient).deleteById(tripId, corrId);
    }

    @Test
    void planTrip_manualStationName_retriesContextWithMobilityDestinationCoords() {
        String corrId = "corr-berlin-hbf";
        TripPlanRequest req = new TripPlanRequest(
                "Hildesheim", "Berlin Hbf", LocalDate.of(2026, 12, 23),
                "08:00", "18:00", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY,
                "en", 100.0, List.of("history"),
                null, null, null, null, null, null
        );
        Station origin = new Station("st-hi", "Hildesheim Hbf", 52.16, 9.95, "DE", "Europe/Berlin", List.of("RAIL"));
        Station dest = new Station("st-be", "Berlin Hauptbahnhof", 52.52498, 13.369114, "DE", "Europe/Berlin", List.of("RAIL"));
        DownstreamDtos.MobilityJourneyResponse mobility = new DownstreamDtos.MobilityJourneyResponse(
                origin, dest, "Europe/Berlin", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY,
                null, null, List.of(), ServiceStatus.COMPLETE, List.of()
        );
        when(mobilityClient.getJourneys(
                "Hildesheim", "Berlin Hbf", LocalDate.of(2026, 12, 23),
                "08:00", "18:00", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY,
                null, null, null, null, corrId)).thenReturn(mobility);
        when(contextClient.getEnrichment(
                "Berlin Hbf", LocalDate.of(2026, 12, 23),
                TravelMode.WALK_TRANSIT, "en", null, null, null, null, corrId))
                .thenThrow(new RuntimeException("404 Not Found: Berlin Hbf"));
        when(contextClient.getEnrichment(
                "Berlin Hbf", LocalDate.of(2026, 12, 23),
                TravelMode.WALK_TRANSIT, "en", 52.52498, 13.369114, "DE", "Europe/Berlin", corrId))
                .thenReturn(sampleContext());
        when(itineraryClient.compose(any(), eq(corrId)))
                .thenReturn(sampleItinerary(ServiceStatus.COMPLETE, List.of()));

        TripPlanResponse response = orchestrationService.planTrip(req, corrId);

        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.warnings()).noneMatch(w -> "CONTEXT_UNAVAILABLE".equals(w.code()));
        assertThat(response.weather()).isNotNull();
        assertThat(response.places()).hasSize(1);
        verify(contextClient).getEnrichment(
                "Berlin Hbf", LocalDate.of(2026, 12, 23),
                TravelMode.WALK_TRANSIT, "en", 52.52498, 13.369114, "DE", "Europe/Berlin", corrId);
    }

    @Test
    void planTrip_allFilterAndExplicitCoords_forwardsInParallelWithoutRetry() {
        String corrId = "corr-all-coords";
        TripPlanRequest req = new TripPlanRequest(
                "Hildesheim", "Kreuzberg, Berlin", LocalDate.of(2026, 12, 23),
                "08:00", "18:00", TravelMode.WALK_TRANSIT, TransitFilter.ALL,
                "en", 100.0, List.of(),
                52.160625, 9.953497, 52.497644, 13.411914, "DE", "Europe/Berlin"
        );
        when(mobilityClient.getJourneys(
                "Hildesheim", "Kreuzberg, Berlin", LocalDate.of(2026, 12, 23),
                "08:00", "18:00", TravelMode.WALK_TRANSIT, TransitFilter.ALL,
                52.160625, 9.953497, 52.497644, 13.411914, corrId))
                .thenReturn(sampleMobility());
        when(contextClient.getEnrichment(
                "Kreuzberg, Berlin", LocalDate.of(2026, 12, 23),
                TravelMode.WALK_TRANSIT, "en", 52.497644, 13.411914, "DE", "Europe/Berlin", corrId))
                .thenReturn(sampleContext());
        when(itineraryClient.compose(any(), eq(corrId)))
                .thenReturn(sampleItinerary(ServiceStatus.COMPLETE, List.of()));

        TripPlanResponse response = orchestrationService.planTrip(req, corrId);

        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.transitFilter()).isEqualTo(TransitFilter.ALL);
        verify(mobilityClient).getJourneys(
                "Hildesheim", "Kreuzberg, Berlin", LocalDate.of(2026, 12, 23),
                "08:00", "18:00", TravelMode.WALK_TRANSIT, TransitFilter.ALL,
                52.160625, 9.953497, 52.497644, 13.411914, corrId);
        verify(contextClient).getEnrichment(
                "Kreuzberg, Berlin", LocalDate.of(2026, 12, 23),
                TravelMode.WALK_TRANSIT, "en", 52.497644, 13.411914, "DE", "Europe/Berlin", corrId);
    }

    @Test
    void refineTrip_callsOnlyItineraryClientWithPinnedPlacesAndCustomInstruction() {
        String corrId = "corr-refine-1";
        DownstreamDtos.ContextEnrichmentResponse context = sampleContext();
        RefineTripRequest req = new RefineTripRequest(
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "Europe/Berlin",
                "DE",
                "08:00",
                "18:00",
                TravelMode.WALK_TRANSIT,
                TransitFilter.REGIONAL_ONLY,
                "en",
                45.0,
                null,
                context.weather(),
                context.holiday(),
                context.places(),
                List.of("wiki-de-1"),
                "Prioritize museums and include at most 1 lunch stop"
        );
        when(itineraryClient.compose(any(), eq(corrId)))
                .thenReturn(sampleItinerary(ServiceStatus.COMPLETE, List.of()));

        TripPlanResponse response = orchestrationService.refineTrip(req, corrId);

        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.transitFilter()).isEqualTo(TransitFilter.REGIONAL_ONLY);
        assertThat(response.weather()).isEqualTo(context.weather());
        assertThat(response.holiday()).isEqualTo(context.holiday());
        assertThat(response.places()).hasSize(1);
        verifyNoInteractions(mobilityClient, contextClient);

        ArgumentCaptor<DownstreamDtos.ComposeItineraryRequest> captor =
                ArgumentCaptor.forClass(DownstreamDtos.ComposeItineraryRequest.class);
        verify(itineraryClient).compose(captor.capture(), eq(corrId));
        assertThat(captor.getValue().pinnedPlaceIds()).containsExactly("wiki-de-1");
        assertThat(captor.getValue().customInstruction())
                .isEqualTo("Prioritize museums and include at most 1 lunch stop");
    }

    private TripPlanRequest sampleRequest() {
        return new TripPlanRequest(
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "08:00",
                "18:00",
                TravelMode.WALK_TRANSIT,
                "en",
                45.0,
                List.of("history")
        );
    }

    private DownstreamDtos.MobilityJourneyResponse sampleMobility() {
        Station origin = new Station("st-1", "Hildesheim Hbf", 52.16, 9.95, "DE", "Europe/Berlin", List.of("RAIL"));
        Station dest = new Station("st-2", "Goslar", 51.91, 10.42, "DE", "Europe/Berlin", List.of("RAIL"));
        TransitLeg leg = new TransitLeg(
                TransitLegMode.REGIONAL_RAIL, "RE10", "erixx", "Bad Harzburg",
                "Hildesheim Hbf", "Goslar",
                OffsetDateTime.parse("2026-12-10T08:15:00+01:00"),
                OffsetDateTime.parse("2026-12-10T09:05:00+01:00"),
                "4", false
        );
        Journey outbound = new Journey(leg.departureTime(), leg.arrivalTime(), 50, 0, List.of(leg));
        return new DownstreamDtos.MobilityJourneyResponse(
                origin, dest, "Europe/Berlin", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY,
                outbound, null, List.of(), ServiceStatus.COMPLETE, List.of()
        );
    }

    private DownstreamDtos.ContextEnrichmentResponse sampleContext() {
        DownstreamDtos.GeoLocation loc = new DownstreamDtos.GeoLocation("Goslar", "DE", 51.906, 10.429, "Europe/Berlin");
        WeatherSummary weather = new WeatherSummary(
                "Europe/Berlin", "Partly cloudy", 20, 8.5, false, null,
                List.of(new HourlyForecast("2026-12-10T09:00", 8.5, 20, 2))
        );
        Place place = new Place(
                "wiki-de-1", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM, 51.9028, 10.4256,
                400, true, PlaceSource.WIKIPEDIA, 1L, "de", "Imperial palace",
                null, "https://de.wikipedia.org/wiki/Kaiserpfalz", null, null, null, null, null, null,
                "Kaiserbleek 6, Goslar", null, null, null
        );
        HolidayInfo holiday = new HolidayInfo(
                LocalDate.of(2026, 12, 25), "Erster Weihnachtstag", "Christmas Day", "DE", true, null,
                "Public holiday in DE (Christmas Day / Erster Weihnachtstag)"
        );
        return new DownstreamDtos.ContextEnrichmentResponse(loc, weather, List.of(place), holiday, ServiceStatus.COMPLETE, List.of());
    }

    private DownstreamDtos.ItineraryServiceResponse sampleItinerary(ServiceStatus status, List<ServiceWarning> warnings) {
        return new DownstreamDtos.ItineraryServiceResponse(
                UUID.randomUUID(),
                false,
                null,
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "Europe/Berlin",
                "DE",
                TravelMode.WALK_TRANSIT,
                "en",
                45.0,
                10.0,
                GenerationMode.LLM,
                "Great trip",
                null,
                null,
                null,
                new DownstreamDtos.WeatherSnapshot("Europe/Berlin", 20, false, "Partly cloudy", 8.5, null),
                null,
                List.of(new DownstreamDtos.PlaceCandidate("wiki-de-1", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM,
                        51.9028, 10.4256, true, "Imperial palace", 10.0,
                        400, "WIKIPEDIA", 1L, "de", null, "https://de.wikipedia.org/wiki/Kaiserpfalz",
                        null, null, null, "Kaiserbleek 6, Goslar", null, null, null)),
                List.of(new ItineraryItem("wiki-de-1", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM, "10:00", "11:30", 10.0, true, "Historic")),
                status,
                warnings,
                Instant.parse("2026-12-10T08:00:00Z")
        );
    }

    private DownstreamDtos.ItineraryServiceResponse sampleSavedItinerary(String shortCode) {
        HolidayInfo holiday = new HolidayInfo(
                LocalDate.of(2026, 12, 25), "Erster Weihnachtstag", "Christmas Day", "DE", true, null,
                "Public holiday in DE (Christmas Day / Erster Weihnachtstag)"
        );
        return new DownstreamDtos.ItineraryServiceResponse(
                UUID.randomUUID(),
                true,
                shortCode,
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "Europe/Berlin",
                "DE",
                TravelMode.WALK_TRANSIT,
                "en",
                45.0,
                10.0,
                GenerationMode.LLM,
                "Great trip",
                null,
                null,
                null,
                new DownstreamDtos.WeatherSnapshot("Europe/Berlin", 20, false, "Partly cloudy",
                        14.5, "High rain probability — consider going on foot."),
                holiday,
                List.of(new DownstreamDtos.PlaceCandidate("wiki-de-3031865", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM,
                        51.9028, 10.4256, true, "Imperial palace", 10.0,
                        400, "WIKIPEDIA", 3031865L, "de", "https://img/thumb.jpg",
                        "https://de.wikipedia.org/wiki/Kaiserpfalz", "german", "10:00-17:00", null,
                        "Kaiserbleek 6, Goslar", "+49 5321 704358",
                        List.of("Vegetarian"), List.of("Wheelchair accessible"))),
                List.of(new ItineraryItem("wiki-de-3031865", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM, "10:00", "11:30", 10.0, true, "Historic")),
                ServiceStatus.COMPLETE,
                List.of(),
                Instant.parse("2026-12-10T08:00:00Z")
        );
    }
}
