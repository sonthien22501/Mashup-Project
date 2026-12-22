package com.trippulse.gateway.controller;

import com.trippulse.gateway.config.CorrelationIdFilter;
import com.trippulse.gateway.dto.GenerationMode;
import com.trippulse.gateway.dto.ItineraryItem;
import com.trippulse.gateway.dto.ItinerarySummary;
import com.trippulse.gateway.dto.PlaceCategory;
import com.trippulse.gateway.dto.ServiceStatus;
import com.trippulse.gateway.dto.SpotStoryResponse;
import com.trippulse.gateway.dto.TransitFilter;
import com.trippulse.gateway.dto.TravelMode;
import com.trippulse.gateway.dto.TripPlanRequest;
import com.trippulse.gateway.dto.TripPlanResponse;
import com.trippulse.gateway.service.ResourceNotFoundException;
import com.trippulse.gateway.service.TripOrchestrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TripGatewayController.class)
@Import({CorrelationIdFilter.class, GlobalExceptionHandler.class})
class TripGatewayControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TripOrchestrationService orchestrationService;

    @Test
    void planTrip_validRequest_returns200AndEchoesCorrelationId() throws Exception {
        UUID tripId = UUID.randomUUID();
        TripPlanResponse response = new TripPlanResponse(
                tripId,
                false,
                null,
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                ServiceStatus.COMPLETE,
                "corr-gw-200",
                "Europe/Berlin",
                "DE",
                TravelMode.WALK_TRANSIT,
                "en",
                null,
                null,
                null,
                List.of(),
                new ItinerarySummary(45.0, 10.0, GenerationMode.LLM, "Great day trip", null, null,
                        List.of(new ItineraryItem("wiki-1", "Kaiserpfalz", PlaceCategory.MUSEUM, "10:00", "11:30", 10.0, true, "Historic"))),
                List.of(),
                Instant.parse("2026-12-10T08:00:00Z")
        );
        when(orchestrationService.planTrip(any(), eq("corr-gw-200"))).thenReturn(response);

        String body = """
                {
                  "origin": "Hildesheim",
                  "destination": "Goslar",
                  "date": "2026-12-10",
                  "startTime": "08:00",
                  "endTime": "18:00",
                  "travelMode": "WALK_TRANSIT",
                  "targetLang": "en",
                  "budgetEur": 45.0
                }
                """;

        mockMvc.perform(post("/api/v1/trips/plan")
                        .header("X-Correlation-ID", "corr-gw-200")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-200"))
                .andExpect(jsonPath("$.tripId").value(tripId.toString()))
                .andExpect(jsonPath("$.saved").value(false))
                .andExpect(jsonPath("$.correlationId").value("corr-gw-200"))
                .andExpect(jsonPath("$.status").value("COMPLETE"));
    }

    @Test
    void saveTrip_validRequest_returns201WithShortCode() throws Exception {
        UUID tripId = UUID.randomUUID();
        TripPlanResponse response = new TripPlanResponse(
                tripId,
                true,
                "TP-7K4M2X",
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                ServiceStatus.COMPLETE,
                "corr-gw-save",
                "Europe/Berlin",
                "DE",
                TravelMode.WALK_TRANSIT,
                "en",
                null,
                null,
                null,
                List.of(),
                new ItinerarySummary(45.0, 10.0, GenerationMode.LLM, "Great day trip", null, null, List.of()),
                List.of(),
                Instant.parse("2026-12-10T08:00:00Z")
        );
        when(orchestrationService.saveTrip(any(), eq("corr-gw-save"))).thenReturn(response);

        String body = """
                {
                  "origin": "Hildesheim",
                  "destination": "Goslar",
                  "date": "2026-12-10",
                  "destinationTimezone": "Europe/Berlin",
                  "countryCode": "DE",
                  "travelMode": "WALK_TRANSIT",
                  "targetLang": "en",
                  "places": [],
                  "itinerary": {
                    "budgetEur": 45.0,
                    "totalEstimatedCostEur": 10.0,
                    "generationMode": "LLM",
                    "items": []
                  }
                }
                """;

        mockMvc.perform(post("/api/v1/trips/save")
                        .header("X-Correlation-ID", "corr-gw-save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-save"))
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.shortCode").value("TP-7K4M2X"));
    }

    @Test
    void getTripByCode_validCode_returns200() throws Exception {
        UUID tripId = UUID.randomUUID();
        TripPlanResponse response = new TripPlanResponse(
                tripId,
                true,
                "TP-7K4M2X",
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                ServiceStatus.COMPLETE,
                "corr-gw-code",
                "Europe/Berlin",
                "DE",
                TravelMode.WALK_TRANSIT,
                "en",
                null,
                null,
                null,
                List.of(),
                new ItinerarySummary(45.0, 10.0, GenerationMode.LLM, "Great day trip", null, null, List.of()),
                List.of(),
                Instant.parse("2026-12-10T08:00:00Z")
        );
        when(orchestrationService.getTripByCode("TP-7K4M2X", "corr-gw-code")).thenReturn(response);

        mockMvc.perform(get("/api/v1/trips/code/{shortCode}", "TP-7K4M2X")
                        .header("X-Correlation-ID", "corr-gw-code"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-code"))
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.shortCode").value("TP-7K4M2X"));
    }

    @Test
    void getTripByCode_invalidFormat_returns400ErrorEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/trips/code/{shortCode}", "!!")
                        .header("X-Correlation-ID", "corr-gw-badcode"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-badcode"))
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.correlationId").value("corr-gw-badcode"));
    }

    @Test
    void getTripByCode_notFound_returns404ErrorEnvelope() throws Exception {
        when(orchestrationService.getTripByCode("TP-NOPE00", "corr-gw-code404"))
                .thenThrow(new ResourceNotFoundException("Trip not found for code: TP-NOPE00"));

        mockMvc.perform(get("/api/v1/trips/code/{shortCode}", "TP-NOPE00")
                        .header("X-Correlation-ID", "corr-gw-code404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-code404"))
                .andExpect(jsonPath("$.code").value("GATEWAY_NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value("corr-gw-code404"));
    }

    @Test
    void planTrip_invalidBudget_returns400ErrorEnvelope() throws Exception {
        String invalidBody = """
                {
                  "origin": "Hildesheim",
                  "destination": "Goslar",
                  "date": "2026-12-10",
                  "startTime": "08:00",
                  "endTime": "18:00",
                  "budgetEur": -10.0
                }
                """;

        mockMvc.perform(post("/api/v1/trips/plan")
                        .header("X-Correlation-ID", "corr-gw-400")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-400"))
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.correlationId").value("corr-gw-400"));
    }

    @Test
    void getTripById_notFound_returns404ErrorEnvelope() throws Exception {
        UUID tripId = UUID.randomUUID();
        when(orchestrationService.getTripById(eq(tripId), eq("corr-gw-404")))
                .thenThrow(new ResourceNotFoundException("Trip not found: " + tripId));

        mockMvc.perform(get("/api/v1/trips/{tripId}", tripId)
                        .header("X-Correlation-ID", "corr-gw-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-404"))
                .andExpect(jsonPath("$.code").value("GATEWAY_NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value("corr-gw-404"));
    }

    @Test
    void deleteTripById_existingTrip_returns204NoContent() throws Exception {
        UUID tripId = UUID.randomUUID();
        doNothing().when(orchestrationService).deleteTrip(tripId, "corr-gw-del-204");

        mockMvc.perform(delete("/api/v1/trips/{tripId}", tripId)
                        .header("X-Correlation-ID", "corr-gw-del-204"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-del-204"));
    }

    @Test
    void deleteTripById_notFound_returns404ErrorEnvelope() throws Exception {
        UUID tripId = UUID.randomUUID();
        doThrow(new ResourceNotFoundException("Trip not found: " + tripId))
                .when(orchestrationService).deleteTrip(tripId, "corr-gw-del-404");

        mockMvc.perform(delete("/api/v1/trips/{tripId}", tripId)
                        .header("X-Correlation-ID", "corr-gw-del-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-del-404"))
                .andExpect(jsonPath("$.code").value("GATEWAY_NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value("corr-gw-del-404"));
    }

    @Test
    void getSpotStory_validParams_returns200() throws Exception {
        SpotStoryResponse story = new SpotStoryResponse(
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
                GenerationMode.LLM,
                false,
                ServiceStatus.COMPLETE,
                List.of()
        );
        when(orchestrationService.getSpotStory(3031865L, "de", "en", null, "corr-story-200"))
                .thenReturn(story);

        mockMvc.perform(get("/api/v1/trips/spots/{pageId}/story", 3031865L)
                        .param("wikiLang", "de")
                        .param("targetLang", "en")
                        .header("X-Correlation-ID", "corr-story-200"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "corr-story-200"))
                .andExpect(jsonPath("$.pageId").value(3031865))
                .andExpect(jsonPath("$.whyFamous").value("Founded in 1254."));
    }

    @Test
    void planTrip_allFilterAndCoords_bindsCleanly() throws Exception {
        UUID tripId = UUID.randomUUID();
        TripPlanResponse response = new TripPlanResponse(
                tripId, false, null, "Hildesheim", "Kreuzberg, Berlin",
                LocalDate.of(2026, 12, 23), ServiceStatus.COMPLETE, "corr-gw-coords",
                "Europe/Berlin", "DE", TravelMode.WALK_TRANSIT, TransitFilter.ALL, "en",
                null, null, null, List.of(),
                new ItinerarySummary(100.0, 0.0, GenerationMode.LLM, "Berlin day", null, null, List.of()),
                List.of(), Instant.parse("2026-12-23T08:00:00Z")
        );
        when(orchestrationService.planTrip(any(TripPlanRequest.class), eq("corr-gw-coords")))
                .thenReturn(response);

        String body = """
                {
                  "origin": "Hildesheim",
                  "destination": "Kreuzberg, Berlin",
                  "date": "2026-12-23",
                  "startTime": "08:00",
                  "endTime": "18:00",
                  "travelMode": "WALK_TRANSIT",
                  "transitFilter": "ALL",
                  "destinationLat": 52.497644,
                  "destinationLon": 13.411914,
                  "destinationCountryCode": "DE",
                  "destinationTimezone": "Europe/Berlin",
                  "targetLang": "en",
                  "budgetEur": 100.0
                }
                """;

        mockMvc.perform(post("/api/v1/trips/plan")
                        .header("X-Correlation-ID", "corr-gw-coords")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transitFilter").value("ALL"));
    }

    @Test
    void refineTrip_validRequest_returns200() throws Exception {
        UUID tripId = UUID.randomUUID();
        TripPlanResponse response = new TripPlanResponse(
                tripId, false, null, "Hildesheim", "Hannover Hbf",
                LocalDate.of(2026, 12, 23), ServiceStatus.COMPLETE, "corr-gw-refine",
                "Europe/Berlin", "DE", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY, "en",
                null, null, null, List.of(),
                new ItinerarySummary(45.0, 8.0, GenerationMode.LLM, "Refined day", null, null, List.of()),
                List.of(), Instant.parse("2026-12-23T08:00:00Z")
        );
        when(orchestrationService.refineTrip(any(), eq("corr-gw-refine"))).thenReturn(response);

        String body = """
                {
                  "origin": "Hildesheim",
                  "destination": "Hannover Hbf",
                  "date": "2026-12-23",
                  "destinationTimezone": "Europe/Berlin",
                  "countryCode": "DE",
                  "startTime": "08:00",
                  "endTime": "18:00",
                  "travelMode": "WALK_TRANSIT",
                  "transitFilter": "REGIONAL_ONLY",
                  "targetLang": "en",
                  "budgetEur": 45.0,
                  "places": [],
                  "pinnedPlaceIds": ["mus-1"],
                  "customInstruction": "More museums"
                }
                """;

        mockMvc.perform(post("/api/v1/trips/refine")
                        .header("X-Correlation-ID", "corr-gw-refine")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-refine"))
                .andExpect(jsonPath("$.itinerary.summary").value("Refined day"));
    }

    @Test
    void refineTrip_blankDestination_returns400() throws Exception {
        String body = """
                {
                  "origin": "Hildesheim",
                  "destination": "",
                  "date": "2026-12-23",
                  "destinationTimezone": "Europe/Berlin",
                  "countryCode": "DE",
                  "startTime": "08:00",
                  "endTime": "18:00",
                  "travelMode": "WALK_TRANSIT",
                  "targetLang": "en",
                  "budgetEur": 45.0,
                  "places": []
                }
                """;

        mockMvc.perform(post("/api/v1/trips/refine")
                        .header("X-Correlation-ID", "corr-gw-refine-400")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Correlation-ID", "corr-gw-refine-400"));
    }
}
