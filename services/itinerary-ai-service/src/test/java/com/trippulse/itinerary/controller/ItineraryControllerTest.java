package com.trippulse.itinerary.controller;

import com.trippulse.itinerary.config.CorrelationIdFilter;
import com.trippulse.itinerary.dto.GenerationMode;
import com.trippulse.itinerary.dto.ItineraryItem;
import com.trippulse.itinerary.dto.ItineraryResponse;
import com.trippulse.itinerary.dto.PlaceCategory;
import com.trippulse.itinerary.dto.ServiceStatus;
import com.trippulse.itinerary.dto.SpotStoryResponse;
import com.trippulse.itinerary.dto.TravelMode;
import com.trippulse.itinerary.service.ItineraryComposerService;
import com.trippulse.itinerary.service.ItineraryNotFoundException;
import com.trippulse.itinerary.service.SpotStoryService;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ItineraryController.class)
@Import({CorrelationIdFilter.class, GlobalExceptionHandler.class})
class ItineraryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ItineraryComposerService itineraryComposerService;

    @MockitoBean
    private SpotStoryService spotStoryService;

    @Test
    void compose_validRequest_returns200OkDraft() throws Exception {
        UUID tripId = UUID.randomUUID();
        ItineraryResponse response = new ItineraryResponse(
                tripId,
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
                "Great day trip",
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(new ItineraryItem("wiki-1", "Kaiserpfalz", PlaceCategory.MUSEUM, "10:00", "11:30", 10.0, true, "Historic")),
                ServiceStatus.COMPLETE,
                List.of(),
                Instant.parse("2026-12-10T08:00:00Z")
        );
        when(itineraryComposerService.compose(any())).thenReturn(response);

        String body = """
                {
                  "origin": "Hildesheim",
                  "destination": "Goslar",
                  "date": "2026-12-10",
                  "destinationTimezone": "Europe/Berlin",
                  "countryCode": "DE",
                  "startTime": "09:00",
                  "endTime": "18:00",
                  "travelMode": "WALK_TRANSIT",
                  "targetLang": "en",
                  "budgetEur": 45.0,
                  "places": []
                }
                """;

        mockMvc.perform(post("/api/v1/itineraries/compose")
                        .header("X-Correlation-ID", "corr-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "corr-123"))
                .andExpect(jsonPath("$.tripId").value(tripId.toString()))
                .andExpect(jsonPath("$.saved").value(false))
                .andExpect(jsonPath("$.shortCode").doesNotExist())
                .andExpect(jsonPath("$.generationMode").value("LLM"));
    }

    @Test
    void save_validRequest_returns201CreatedWithShortCode() throws Exception {
        UUID tripId = UUID.randomUUID();
        ItineraryResponse response = new ItineraryResponse(
                tripId,
                true,
                "TP-7K4M2X",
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
                "Great day trip",
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(new ItineraryItem("wiki-1", "Kaiserpfalz", PlaceCategory.MUSEUM, "10:00", "11:30", 10.0, true, "Historic")),
                ServiceStatus.COMPLETE,
                List.of(),
                Instant.parse("2026-12-10T08:00:00Z")
        );
        when(itineraryComposerService.save(any())).thenReturn(response);

        String body = """
                {
                  "origin": "Hildesheim",
                  "destination": "Goslar",
                  "date": "2026-12-10",
                  "destinationTimezone": "Europe/Berlin",
                  "countryCode": "DE",
                  "travelMode": "WALK_TRANSIT",
                  "targetLang": "en",
                  "budgetEur": 45.0,
                  "totalEstimatedCostEur": 10.0,
                  "generationMode": "LLM",
                  "places": [],
                  "items": [],
                  "status": "COMPLETE",
                  "warnings": []
                }
                """;

        mockMvc.perform(post("/api/v1/itineraries/save")
                        .header("X-Correlation-ID", "corr-save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-ID", "corr-save"))
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.shortCode").value("TP-7K4M2X"));
    }

    @Test
    void getByShortCode_found_returns200() throws Exception {
        UUID tripId = UUID.randomUUID();
        ItineraryResponse response = new ItineraryResponse(
                tripId,
                true,
                "TP-7K4M2X",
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
                "Great day trip",
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                ServiceStatus.COMPLETE,
                List.of(),
                Instant.parse("2026-12-10T08:00:00Z")
        );
        when(itineraryComposerService.getByShortCode("TP-7K4M2X")).thenReturn(response);

        mockMvc.perform(get("/api/v1/itineraries/code/{shortCode}", "TP-7K4M2X")
                        .header("X-Correlation-ID", "corr-code"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "corr-code"))
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.shortCode").value("TP-7K4M2X"));
    }

    @Test
    void getByShortCode_notFound_returns404ErrorEnvelope() throws Exception {
        when(itineraryComposerService.getByShortCode("TP-NOPE00"))
                .thenThrow(new ItineraryNotFoundException("TP-NOPE00"));

        mockMvc.perform(get("/api/v1/itineraries/code/{shortCode}", "TP-NOPE00")
                        .header("X-Correlation-ID", "corr-code-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "corr-code-404"))
                .andExpect(jsonPath("$.code").value("ITINERARY_NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value("corr-code-404"));
    }

    @Test
    void compose_missingRequiredFields_returns400ErrorEnvelope() throws Exception {
        String invalidBody = """
                {
                  "origin": "A",
                  "budgetEur": -5
                }
                """;

        mockMvc.perform(post("/api/v1/itineraries/compose")
                        .header("X-Correlation-ID", "corr-bad")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Correlation-ID", "corr-bad"))
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.correlationId").value("corr-bad"));
    }

    @Test
    void getById_notFound_returns404ErrorEnvelope() throws Exception {
        UUID tripId = UUID.randomUUID();
        when(itineraryComposerService.getByTripId(tripId))
                .thenThrow(new ItineraryNotFoundException(tripId));

        mockMvc.perform(get("/api/v1/itineraries/{tripId}", tripId)
                        .header("X-Correlation-ID", "corr-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "corr-404"))
                .andExpect(jsonPath("$.code").value("ITINERARY_NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value("corr-404"));
    }

    @Test
    void deleteById_existingId_returns204NoContent() throws Exception {
        UUID tripId = UUID.randomUUID();
        doNothing().when(itineraryComposerService).deleteByTripId(tripId);

        mockMvc.perform(delete("/api/v1/itineraries/{tripId}", tripId)
                        .header("X-Correlation-ID", "corr-del-204"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("X-Correlation-ID", "corr-del-204"));
    }

    @Test
    void deleteById_notFound_returns404ErrorEnvelope() throws Exception {
        UUID tripId = UUID.randomUUID();
        doThrow(new ItineraryNotFoundException(tripId))
                .when(itineraryComposerService).deleteByTripId(tripId);

        mockMvc.perform(delete("/api/v1/itineraries/{tripId}", tripId)
                        .header("X-Correlation-ID", "corr-del-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "corr-del-404"))
                .andExpect(jsonPath("$.code").value("ITINERARY_NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value("corr-del-404"));
    }

    @Test
    void spotStory_validRequest_returns200() throws Exception {
        SpotStoryResponse response = new SpotStoryResponse(
                3031865L,
                "Großes Heiliges Kreuz",
                "de",
                "en",
                null,
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz",
                "Founded in 1254.",
                List.of("Medieval hospice"),
                "Visit courtyard.",
                "de.wikipedia.org",
                GenerationMode.LLM,
                false,
                ServiceStatus.COMPLETE,
                List.of()
        );
        when(spotStoryService.generateStory(any())).thenReturn(response);

        String body = """
                {
                  "pageId": 3031865,
                  "title": "Großes Heiliges Kreuz",
                  "wikiLang": "de",
                  "targetLang": "en",
                  "extract": "Founded in 1254.",
                  "sourceUrl": "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz"
                }
                """;

        mockMvc.perform(post("/api/v1/itineraries/spot-story")
                        .header("X-Correlation-ID", "corr-story")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "corr-story"))
                .andExpect(jsonPath("$.pageId").value(3031865))
                .andExpect(jsonPath("$.groundedSource").value("de.wikipedia.org"));
    }
}
