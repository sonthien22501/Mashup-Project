package com.trippulse.mobility.service;

import com.trippulse.mobility.client.TransitousClient;
import com.trippulse.mobility.client.TransitousDtos.TransitousArea;
import com.trippulse.mobility.client.TransitousDtos.TransitousItinerary;
import com.trippulse.mobility.client.TransitousDtos.TransitousLeg;
import com.trippulse.mobility.client.TransitousDtos.TransitousPlanResponse;
import com.trippulse.mobility.client.TransitousDtos.TransitousStop;
import com.trippulse.mobility.client.TransitousDtos.TransitousStopRef;
import com.trippulse.mobility.dto.JourneyResponse;
import com.trippulse.mobility.dto.ServiceStatus;
import com.trippulse.mobility.dto.StationSearchResponse;
import com.trippulse.mobility.dto.TransitFilter;
import com.trippulse.mobility.dto.TransitLegMode;
import com.trippulse.mobility.dto.TravelMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MobilityServiceTest {

    @Mock
    private TransitousClient transitousClient;

    private MobilityService mobilityService;

    @BeforeEach
    void setUp() {
        mobilityService = new MobilityService(transitousClient);
    }

    @Test
    void searchStations_mapsTransitousStopsAndFallbackTimezone() {
        when(transitousClient.geocode("Hildesheim")).thenReturn(List.of(
                new TransitousStop("STOP", "Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922",
                        52.160625, 9.953497, "DE", "Europe/Berlin",
                        List.of("HIGHSPEED_RAIL", "REGIONAL_RAIL", "SUBURBAN", "BUS")),
                new TransitousStop("STOP", "Hildesheim Ostbahnhof", "de-DELFI_de:03254:9923",
                        52.155, 9.965, "DE", " ",
                        List.of("REGIONAL_RAIL")),
                new TransitousStop("STOP", "Extra Stop Ignored By Limit", "de-DELFI_de:03254:9999",
                        52.15, 9.95, "DE", null, List.of("BUS"))
        ));

        StationSearchResponse response = mobilityService.searchStations("Hildesheim", 2);

        assertThat(response.query()).isEqualTo("Hildesheim");
        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.warnings()).isEmpty();
        assertThat(response.stations()).hasSize(2);
        assertThat(response.stations().get(0).countryCode()).isEqualTo("DE");
        assertThat(response.stations().get(0).timezone()).isEqualTo("Europe/Berlin");
        assertThat(response.stations().get(1).timezone()).isEqualTo("Europe/Berlin");
    }

    @Test
    void planJourneys_bikeTransit_passesPreAndPostBikeModesAndConvertsUtcToDestTimezone() {
        TransitousStop origin = new TransitousStop(
                "STOP", "Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922",
                52.160625, 9.953497, "DE", "Europe/Berlin", List.of("REGIONAL_RAIL"));
        TransitousStop destination = new TransitousStop(
                "STOP", "Amsterdam Centraal", "nl-NS_8400058",
                52.379128, 4.900272, "NL", "Europe/Amsterdam", List.of("HIGHSPEED_RAIL", "REGIONAL_RAIL"));

        when(transitousClient.geocode("de-DELFI_de:03254:9922")).thenReturn(List.of(origin));
        when(transitousClient.geocode("nl-NS_8400058")).thenReturn(List.of(destination));

        TransitousPlanResponse outboundPlan = new TransitousPlanResponse(List.of(
                new TransitousItinerary(
                        2580,
                        "2026-12-10T08:05:00Z",
                        "2026-12-10T08:48:00Z",
                        0,
                        List.of(
                                new TransitousLeg("BIKE", "2026-12-10T08:05:00Z", "2026-12-10T08:10:00Z",
                                        null, null, null, null, false, false,
                                        new TransitousStopRef("Hildesheim Origin", "origin"),
                                        new TransitousStopRef("Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922")),
                                new TransitousLeg("REGIONAL_RAIL", "2026-12-10T08:14:00Z", "2026-12-10T08:48:00Z",
                                        "RE10 (83459)", "RE10 (83459)", "erixx", "Bad Harzburg Bahnhof", false, false,
                                        new TransitousStopRef("Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922"),
                                        new TransitousStopRef("Amsterdam Centraal", "nl-NS_8400058"))
                        )
                )
        ));
        TransitousPlanResponse returnPlan = new TransitousPlanResponse(List.of(
                new TransitousItinerary(
                        2340,
                        "2026-12-10T16:30:00Z",
                        "2026-12-10T17:09:00Z",
                        0,
                        List.of(
                                new TransitousLeg("REGIONAL_RAIL", "2026-12-10T16:30:00Z", "2026-12-10T17:09:00Z",
                                        "RE10", "RE10", "erixx", "Hildesheim Hbf", false, false,
                                        new TransitousStopRef("Amsterdam Centraal", "nl-NS_8400058"),
                                        new TransitousStopRef("Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922"))
                        )
                )
        ));

        when(transitousClient.plan(
                eq("de-DELFI_de:03254:9922"),
                eq("nl-NS_8400058"),
                eq("2026-12-10T07:00:00Z"),
                eq(TravelMode.BIKE_TRANSIT),
                eq(TransitFilter.REGIONAL_ONLY)
        )).thenReturn(outboundPlan);
        when(transitousClient.plan(
                eq("nl-NS_8400058"),
                eq("de-DELFI_de:03254:9922"),
                eq("2026-12-10T16:30:00Z"),
                eq(TravelMode.BIKE_TRANSIT),
                eq(TransitFilter.REGIONAL_ONLY)
        )).thenReturn(returnPlan);

        JourneyResponse response = mobilityService.planJourneys(
                "de-DELFI_de:03254:9922",
                "nl-NS_8400058",
                LocalDate.of(2026, 12, 10),
                LocalTime.of(8, 0),
                LocalTime.of(17, 30),
                TravelMode.BIKE_TRANSIT
        );

        verify(transitousClient).plan("de-DELFI_de:03254:9922", "nl-NS_8400058",
                "2026-12-10T07:00:00Z", TravelMode.BIKE_TRANSIT, TransitFilter.REGIONAL_ONLY);
        verify(transitousClient).plan("nl-NS_8400058", "de-DELFI_de:03254:9922",
                "2026-12-10T16:30:00Z", TravelMode.BIKE_TRANSIT, TransitFilter.REGIONAL_ONLY);

        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.destinationTimezone()).isEqualTo("Europe/Amsterdam");
        assertThat(response.travelMode()).isEqualTo(TravelMode.BIKE_TRANSIT);
        assertThat(response.transitFilter()).isEqualTo(TransitFilter.REGIONAL_ONLY);
        assertThat(response.outbound()).isNotNull();
        assertThat(response.outbound().durationMinutes()).isEqualTo(43);
        assertThat(response.outbound().departureTime()).isEqualTo(OffsetDateTime.parse("2026-12-10T09:05:00+01:00"));
        assertThat(response.outbound().legs()).hasSize(2);
        assertThat(response.outbound().legs().get(0).mode()).isEqualTo(TransitLegMode.BIKE);
        assertThat(response.outbound().legs().get(1).mode()).isEqualTo(TransitLegMode.REGIONAL_RAIL);
        assertThat(response.outbound().legs().get(1).lineName()).isEqualTo("RE10 (83459)");
        assertThat(response.outbound().legs().get(1).operatorName()).isEqualTo("erixx");
        assertThat(response.outbound().legs().get(1).platform()).isNull();
        assertThat(response.returnJourney()).isNotNull();
        assertThat(response.returnJourney().durationMinutes()).isEqualTo(39);
        assertThat(response.advisories())
                .anyMatch(a -> a.toLowerCase().contains("bicycle"))
                .noneMatch(a -> a.contains("BIKE_TRANSIT") || a.contains("WALK_TRANSIT"));
    }

    @Test
    void planJourneys_emptyItineraries_returnsPartialWithWarning() {
        TransitousStop origin = new TransitousStop(
                "STOP", "Origin Stop", "origin-1", 52.0, 9.0, "DE", "Europe/Berlin", List.of("BUS"));
        TransitousStop destination = new TransitousStop(
                "STOP", "Remote EU Town", "dest-1", 49.0, 12.0, "DE", "Europe/Berlin", List.of("BUS"));

        when(transitousClient.geocode("origin-1")).thenReturn(List.of(origin));
        when(transitousClient.geocode("dest-1")).thenReturn(List.of(destination));
        when(transitousClient.plan(eq("origin-1"), eq("dest-1"), any(), eq(TravelMode.WALK_TRANSIT), eq(TransitFilter.REGIONAL_ONLY)))
                .thenReturn(new TransitousPlanResponse(List.of()));

        JourneyResponse response = mobilityService.planJourneys(
                "origin-1", "dest-1", LocalDate.of(2026, 12, 10),
                LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.outbound()).isNull();
        assertThat(response.returnJourney()).isNull();
        assertThat(response.warnings())
                .anyMatch(w -> w.service().equals("mobility-service")
                        && w.code().equals("MOBILITY_NO_ITINERARIES")
                        && w.message().contains("Try switching to All trains (incl. ICE)."));
    }

    @Test
    void planJourneys_returnLegFailure_keepsOutboundAndReturnsPartialWarning() {
        TransitousStop origin = new TransitousStop(
                "STOP", "Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922",
                52.16, 9.95, "DE", "Europe/Berlin", List.of("REGIONAL_RAIL"));
        TransitousStop destination = new TransitousStop(
                "STOP", "Goslar Bahnhof", "de-DELFI_de:03153:5982",
                51.90, 10.42, "DE", "Europe/Berlin", List.of("REGIONAL_RAIL"));

        when(transitousClient.geocode("origin")).thenReturn(List.of(origin));
        when(transitousClient.geocode("dest")).thenReturn(List.of(destination));
        when(transitousClient.plan(eq("de-DELFI_de:03254:9922"), eq("de-DELFI_de:03153:5982"), any(), any(), any()))
                .thenReturn(new TransitousPlanResponse(List.of(
                        new TransitousItinerary(2340, "2026-12-10T08:14:00Z", "2026-12-10T08:53:00Z", 0, List.of())
                )));
        when(transitousClient.plan(eq("de-DELFI_de:03153:5982"), eq("de-DELFI_de:03254:9922"), any(), any(), any()))
                .thenReturn(new TransitousPlanResponse(List.of()));

        JourneyResponse response = mobilityService.planJourneys(
                "origin", "dest", LocalDate.of(2026, 12, 10),
                LocalTime.of(8, 0), LocalTime.of(17, 30), TravelMode.WALK_TRANSIT);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.outbound()).isNotNull();
        assertThat(response.returnJourney()).isNull();
        assertThat(response.warnings())
                .anyMatch(w -> w.code().equals("MOBILITY_RETURN_UNAVAILABLE"));
    }

    @Test
    void planJourneys_stationNotFound_throwsStationNotFoundException() {
        when(transitousClient.geocode("NowhereStation")).thenReturn(List.of());

        assertThatThrownBy(() -> mobilityService.planJourneys(
                "NowhereStation", "Goslar", LocalDate.of(2026, 12, 10),
                LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT))
                .isInstanceOf(StationNotFoundException.class);
    }

    @Test
    void searchStations_keepsStopsPlacesAndAddressesFiltersUnknownAndDeduplicates() {
        List<TransitousArea> berlinAreas = List.of(
                new TransitousArea("Berlin", 4, true),
                new TransitousArea("Friedrichshain-Kreuzberg", 9, false)
        );
        List<TransitousArea> hildesheimAreas = List.of(
                new TransitousArea("Hildesheim", 8, true)
        );
        when(transitousClient.geocode("Berlin Kreuzberg")).thenReturn(List.of(
                new TransitousStop("PLACE", "Kreuzberg", "node/262328235",
                        52.4976443, 13.411914, "DE", "Europe/Berlin", List.of(), berlinAreas),
                new TransitousStop("PLACE", "Kreuzberg", "way/999999",
                        52.498, 13.412, "DE", "Europe/Berlin", List.of(), berlinAreas),
                new TransitousStop("ADDRESS", "Blauer Kamp 40", "",
                        52.1399542, 9.9718626, "DE", "Europe/Berlin", List.of(), hildesheimAreas),
                new TransitousStop("UNKNOWN", "Ignored Type", "unk/1",
                        52.49, 13.38, "DE", "Europe/Berlin", List.of(), berlinAreas),
                new TransitousStop("STOP", "Kottbusser Tor", "de-DELFI_de:11000:900013102",
                        52.499, 13.418, "DE", "Europe/Berlin", List.of("SUBWAY", "BUS"), berlinAreas)
        ));

        StationSearchResponse response = mobilityService.searchStations("Berlin Kreuzberg", 5);

        assertThat(response.stations()).hasSize(3);
        assertThat(response.stations().get(0).name()).isEqualTo("Kreuzberg");
        assertThat(response.stations().get(0).placeType()).isEqualTo("PLACE");
        assertThat(response.stations().get(0).area()).isEqualTo("Berlin");
        assertThat(response.stations().get(1).name()).isEqualTo("Blauer Kamp 40");
        assertThat(response.stations().get(1).placeType()).isEqualTo("ADDRESS");
        assertThat(response.stations().get(1).id()).isEqualTo("addr:52.139954,9.971863");
        assertThat(response.stations().get(1).area()).isEqualTo("Hildesheim");
        assertThat(response.stations().get(2).name()).isEqualTo("Kottbusser Tor");
        assertThat(response.stations().get(2).placeType()).isEqualTo("STOP");
    }

    @Test
    void planJourneys_addressOrigin_routesWithCoordinatesAndMapsBusAndRailLegs() {
        TransitousStop origin = new TransitousStop(
                "ADDRESS", "Blauer Kamp 40", "",
                52.1399542, 9.9718626, "DE", "Europe/Berlin", List.of(),
                List.of(new TransitousArea("Hildesheim", 8, true)));
        TransitousStop destination = new TransitousStop(
                "STOP", "Hannover Hbf", "de-DELFI_de:03241:31",
                52.376764, 9.741016, "DE", "Europe/Berlin", List.of("HIGHSPEED_RAIL", "REGIONAL_RAIL"));

        when(transitousClient.geocode("Blauer Kamp 40, Hildesheim")).thenReturn(List.of(origin));
        when(transitousClient.geocode("Hannover Hbf")).thenReturn(List.of(destination));
        when(transitousClient.plan(
                eq("52.139954,9.971863"),
                eq("de-DELFI_de:03241:31"),
                any(),
                eq(TravelMode.WALK_TRANSIT),
                eq(TransitFilter.REGIONAL_ONLY)
        )).thenReturn(new TransitousPlanResponse(List.of(
                new TransitousItinerary(3000, "2026-12-23T07:00:00Z", "2026-12-23T07:50:00Z", 1, List.of(
                        new TransitousLeg("WALK", "2026-12-23T07:00:00Z", "2026-12-23T07:05:00Z",
                                null, null, null, null, false, false,
                                new TransitousStopRef("Blauer Kamp 40", ""),
                                new TransitousStopRef("Hildesheim Bushaltestelle", "de-DELFI_bus:1")),
                        new TransitousLeg("BUS", "2026-12-23T07:06:00Z", "2026-12-23T07:18:00Z",
                                "4", "4", "SVHI", "Hildesheim Hbf", false, false,
                                new TransitousStopRef("Hildesheim Bushaltestelle", "de-DELFI_bus:1"),
                                new TransitousStopRef("Hildesheim Hbf", "de-DELFI_de:03254:9922")),
                        new TransitousLeg("REGIONAL_RAIL", "2026-12-23T07:22:00Z", "2026-12-23T07:50:00Z",
                                "RE10", "RE10", "erixx", "Hannover Hbf", false, false,
                                new TransitousStopRef("Hildesheim Hbf", "de-DELFI_de:03254:9922"),
                                new TransitousStopRef("Hannover Hbf", "de-DELFI_de:03241:31"))
                ))
        )));

        JourneyResponse response = mobilityService.planJourneys(
                "Blauer Kamp 40, Hildesheim", "Hannover Hbf", LocalDate.of(2026, 12, 23),
                LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT);

        verify(transitousClient).plan(
                eq("52.139954,9.971863"),
                eq("de-DELFI_de:03241:31"),
                any(),
                eq(TravelMode.WALK_TRANSIT),
                eq(TransitFilter.REGIONAL_ONLY));
        assertThat(response.originStation().id()).isEqualTo("addr:52.139954,9.971863");
        assertThat(response.originStation().placeType()).isEqualTo("ADDRESS");
        assertThat(response.outbound()).isNotNull();
        assertThat(response.outbound().legs())
                .extracting(leg -> leg.mode())
                .containsExactly(TransitLegMode.WALK, TransitLegMode.BUS, TransitLegMode.REGIONAL_RAIL);
    }

    @Test
    void planJourneys_placeDestination_routesWithCoordinatesAndMapsRegionalFastRail() {
        TransitousStop origin = new TransitousStop(
                "STOP", "Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922",
                52.160625, 9.953497, "DE", "Europe/Berlin", List.of("REGIONAL_RAIL"));
        TransitousStop destination = new TransitousStop(
                "PLACE", "Kreuzberg", "node/262328235",
                52.4976443, 13.411914, "DE", "Europe/Berlin", List.of(),
                List.of(new TransitousArea("Berlin", 4, true)));

        when(transitousClient.geocode("Hildesheim")).thenReturn(List.of(origin));
        when(transitousClient.geocode("Kreuzberg")).thenReturn(List.of(destination));
        when(transitousClient.plan(
                eq("de-DELFI_de:03254:9922"),
                eq("52.497644,13.411914"),
                any(),
                eq(TravelMode.WALK_TRANSIT),
                eq(TransitFilter.REGIONAL_ONLY)
        )).thenReturn(new TransitousPlanResponse(List.of(
                new TransitousItinerary(7200, "2026-12-23T07:00:00Z", "2026-12-23T09:00:00Z", 1, List.of(
                        new TransitousLeg("REGIONAL_FAST_RAIL", "2026-12-23T07:00:00Z", "2026-12-23T08:40:00Z",
                                "RE1", "RE1", "ODEG", "Frankfurt (Oder)", false, false,
                                new TransitousStopRef("Hildesheim Hbf", "de-DELFI_de:03254:9922"),
                                new TransitousStopRef("Berlin Hbf", "de-DELFI_de:11000:900003201"))
                ))
        )));

        JourneyResponse response = mobilityService.planJourneys(
                "Hildesheim", "Kreuzberg", LocalDate.of(2026, 12, 23),
                LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT,
                null, null, null, null, null);

        verify(transitousClient).plan(
                eq("de-DELFI_de:03254:9922"),
                eq("52.497644,13.411914"),
                any(),
                eq(TravelMode.WALK_TRANSIT),
                eq(TransitFilter.REGIONAL_ONLY));
        assertThat(response.transitFilter()).isEqualTo(TransitFilter.REGIONAL_ONLY);
        assertThat(response.outbound().legs().get(0).mode()).isEqualTo(TransitLegMode.REGIONAL_RAIL);
    }

    @Test
    void planJourneys_explicitCoordinatesAndAllFilter_routesDirectlyEvenWhenGeocodeEmpty() {
        TransitousStop origin = new TransitousStop(
                "STOP", "Hildesheim Hauptbahnhof", "de-DELFI_de:03254:9922",
                52.160625, 9.953497, "DE", "Europe/Berlin", List.of("HIGHSPEED_RAIL"));
        when(transitousClient.geocode("Hildesheim")).thenReturn(List.of(origin));
        when(transitousClient.geocode("Custom Landmark")).thenReturn(List.of());
        when(transitousClient.plan(
                eq("de-DELFI_de:03254:9922"),
                eq("52.516275,13.377704"),
                any(),
                eq(TravelMode.WALK_TRANSIT),
                eq(TransitFilter.ALL)
        )).thenReturn(new TransitousPlanResponse(List.of(
                new TransitousItinerary(5400, "2026-12-23T07:00:00Z", "2026-12-23T08:30:00Z", 0, List.of())
        )));

        JourneyResponse response = mobilityService.planJourneys(
                "Hildesheim", "Custom Landmark", LocalDate.of(2026, 12, 23),
                LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT,
                TransitFilter.ALL, null, null, 52.516275, 13.377704);

        assertThat(response.transitFilter()).isEqualTo(TransitFilter.ALL);
        assertThat(response.outbound()).isNotNull();
        assertThat(response.destinationStation().lat()).isEqualTo(52.516275);
        assertThat(response.destinationStation().lon()).isEqualTo(13.377704);
    }
}
