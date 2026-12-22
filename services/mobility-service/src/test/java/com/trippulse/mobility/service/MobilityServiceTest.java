package com.trippulse.mobility.service;

import com.trippulse.mobility.client.TransitousClient;
import com.trippulse.mobility.client.TransitousDtos.TransitousItinerary;
import com.trippulse.mobility.client.TransitousDtos.TransitousLeg;
import com.trippulse.mobility.client.TransitousDtos.TransitousPlanResponse;
import com.trippulse.mobility.client.TransitousDtos.TransitousStop;
import com.trippulse.mobility.client.TransitousDtos.TransitousStopRef;
import com.trippulse.mobility.dto.JourneyResponse;
import com.trippulse.mobility.dto.ServiceStatus;
import com.trippulse.mobility.dto.StationSearchResponse;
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
                eq(TravelMode.BIKE_TRANSIT)
        )).thenReturn(outboundPlan);
        when(transitousClient.plan(
                eq("nl-NS_8400058"),
                eq("de-DELFI_de:03254:9922"),
                eq("2026-12-10T16:30:00Z"),
                eq(TravelMode.BIKE_TRANSIT)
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
                "2026-12-10T07:00:00Z", TravelMode.BIKE_TRANSIT);
        verify(transitousClient).plan("nl-NS_8400058", "de-DELFI_de:03254:9922",
                "2026-12-10T16:30:00Z", TravelMode.BIKE_TRANSIT);

        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.destinationTimezone()).isEqualTo("Europe/Amsterdam");
        assertThat(response.travelMode()).isEqualTo(TravelMode.BIKE_TRANSIT);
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
        when(transitousClient.plan(eq("origin-1"), eq("dest-1"), any(), eq(TravelMode.WALK_TRANSIT)))
                .thenReturn(new TransitousPlanResponse(List.of()));

        JourneyResponse response = mobilityService.planJourneys(
                "origin-1", "dest-1", LocalDate.of(2026, 12, 10),
                LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.outbound()).isNull();
        assertThat(response.returnJourney()).isNull();
        assertThat(response.warnings())
                .anyMatch(w -> w.service().equals("mobility-service") && w.code().equals("MOBILITY_NO_ITINERARIES"));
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
        when(transitousClient.plan(eq("de-DELFI_de:03254:9922"), eq("de-DELFI_de:03153:5982"), any(), any()))
                .thenReturn(new TransitousPlanResponse(List.of(
                        new TransitousItinerary(2340, "2026-12-10T08:14:00Z", "2026-12-10T08:53:00Z", 0, List.of())
                )));
        when(transitousClient.plan(eq("de-DELFI_de:03153:5982"), eq("de-DELFI_de:03254:9922"), any(), any()))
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
}
