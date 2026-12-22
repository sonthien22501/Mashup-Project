package com.trippulse.mobility.controller;

import com.trippulse.mobility.config.CorrelationIdFilter;
import com.trippulse.mobility.dto.JourneyResponse;
import com.trippulse.mobility.dto.ServiceStatus;
import com.trippulse.mobility.dto.Station;
import com.trippulse.mobility.dto.StationSearchResponse;
import com.trippulse.mobility.dto.TransitFilter;
import com.trippulse.mobility.dto.TravelMode;
import com.trippulse.mobility.service.MobilityService;
import com.trippulse.mobility.service.StationNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MobilityController.class)
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class})
class MobilityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MobilityService mobilityService;

    @Test
    void getStations_validQuery_returns200AndEchoesCorrelationId() throws Exception {
        Station station = new Station(
                "de-DELFI_de:03254:9922", "Hildesheim Hauptbahnhof",
                52.160625, 9.953497, "DE", "Europe/Berlin",
                List.of("HIGHSPEED_RAIL", "REGIONAL_RAIL"));
        when(mobilityService.searchStations("Hildesheim", 5))
                .thenReturn(new StationSearchResponse("Hildesheim", List.of(station), ServiceStatus.COMPLETE, List.of()));

        mockMvc.perform(get("/api/v1/mobility/stations")
                        .param("query", "Hildesheim")
                        .header("X-Correlation-ID", "7f8c2a1b-4d3e-4a9b-8c1d-2e3f4a5b6c7d"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "7f8c2a1b-4d3e-4a9b-8c1d-2e3f4a5b6c7d"))
                .andExpect(jsonPath("$.query").value("Hildesheim"))
                .andExpect(jsonPath("$.status").value("COMPLETE"))
                .andExpect(jsonPath("$.stations[0].id").value("de-DELFI_de:03254:9922"))
                .andExpect(jsonPath("$.stations[0].countryCode").value("DE"))
                .andExpect(jsonPath("$.stations[0].timezone").value("Europe/Berlin"));
    }

    @Test
    void getStations_tooShortQuery_returns400ErrorEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/mobility/stations")
                        .param("query", "a")
                        .header("X-Correlation-ID", "corr-400"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Correlation-ID", "corr-400"))
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.correlationId").value("corr-400"));
    }

    @Test
    void getJourneys_stationNotFound_returns404ErrorEnvelope() throws Exception {
        when(mobilityService.planJourneys(
                "UnknownOrigin", "Goslar",
                LocalDate.of(2026, 12, 10), LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT,
                TransitFilter.REGIONAL_ONLY, null, null, null, null))
                .thenThrow(new StationNotFoundException("Station not found: UnknownOrigin"));

        mockMvc.perform(get("/api/v1/mobility/journeys")
                        .param("origin", "UnknownOrigin")
                        .param("destination", "Goslar")
                        .param("date", "2026-12-10")
                        .param("departureTime", "08:00")
                        .header("X-Correlation-ID", "corr-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "corr-404"))
                .andExpect(jsonPath("$.code").value("MOBILITY_STATION_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Station not found: UnknownOrigin"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.correlationId").value("corr-404"));
    }

    @Test
    void getJourneys_allFilterAndCoords_bindsCleanly() throws Exception {
        Station origin = new Station("orig-1", "Hildesheim", 52.16, 9.95, "DE", "Europe/Berlin", List.of(), "STOP", null);
        Station dest = new Station("52.497644,13.411914", "Kreuzberg", 52.497644, 13.411914, "DE", "Europe/Berlin", List.of(), "PLACE", "Berlin");
        when(mobilityService.planJourneys(
                "Hildesheim", "Kreuzberg",
                LocalDate.of(2026, 12, 23), LocalTime.of(8, 0), null, TravelMode.WALK_TRANSIT,
                TransitFilter.ALL, null, null, 52.497644, 13.411914))
                .thenReturn(new JourneyResponse(
                        origin, dest, "Europe/Berlin", TravelMode.WALK_TRANSIT, TransitFilter.ALL,
                        null, null, List.of(), ServiceStatus.PARTIAL, List.of()));

        mockMvc.perform(get("/api/v1/mobility/journeys")
                        .param("origin", "Hildesheim")
                        .param("destination", "Kreuzberg")
                        .param("date", "2026-12-23")
                        .param("departureTime", "08:00")
                        .param("transitFilter", "ALL")
                        .param("destinationLat", "52.497644")
                        .param("destinationLon", "13.411914"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transitFilter").value("ALL"))
                .andExpect(jsonPath("$.destinationStation.placeType").value("PLACE"))
                .andExpect(jsonPath("$.destinationStation.area").value("Berlin"));
    }
}
