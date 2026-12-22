package com.trippulse.context.controller;

import com.trippulse.context.config.CorrelationIdFilter;
import com.trippulse.context.dto.ContextEnrichmentResponse;
import com.trippulse.context.dto.GeoLocation;
import com.trippulse.context.dto.ServiceStatus;
import com.trippulse.context.dto.TravelMode;
import com.trippulse.context.dto.WeatherSummary;
import com.trippulse.context.service.ContextEnrichmentService;
import com.trippulse.context.service.LocationNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ContextController.class)
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class})
class ContextControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ContextEnrichmentService contextEnrichmentService;

    @Test
    void getEnrichment_validParams_returns200WithCorrelationId() throws Exception {
        ContextEnrichmentResponse response = new ContextEnrichmentResponse(
                new GeoLocation("Goslar", 51.90425, 10.42766, "DE", "Niedersachsen", "Europe/Berlin"),
                new WeatherSummary("Europe/Berlin", "Light rain", 88, 3.4, true, null, List.of()),
                List.of(),
                null,
                ServiceStatus.COMPLETE,
                List.of()
        );
        when(contextEnrichmentService.enrich(
                "Goslar", LocalDate.of(2026, 12, 10), TravelMode.WALK_TRANSIT, "en", null, null,
                null, null, null, null))
                .thenReturn(response);

        mockMvc.perform(get("/api/v1/context/enrichment")
                        .param("destination", "Goslar")
                        .param("date", "2026-12-10")
                        .header("X-Correlation-ID", "ctx-corr-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", "ctx-corr-1"))
                .andExpect(jsonPath("$.location.name").value("Goslar"))
                .andExpect(jsonPath("$.location.countryCode").value("DE"))
                .andExpect(jsonPath("$.weather.maxRainProbability").value(88))
                .andExpect(jsonPath("$.status").value("COMPLETE"));
    }

    @Test
    void getEnrichment_unknownDestination_returns404ErrorEnvelope() throws Exception {
        when(contextEnrichmentService.enrich(
                "Atlantis", LocalDate.of(2026, 12, 10), TravelMode.WALK_TRANSIT, "en", null, null,
                null, null, null, null))
                .thenThrow(new LocationNotFoundException("Destination not found: Atlantis"));

        mockMvc.perform(get("/api/v1/context/enrichment")
                        .param("destination", "Atlantis")
                        .param("date", "2026-12-10")
                        .header("X-Correlation-ID", "ctx-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "ctx-404"))
                .andExpect(jsonPath("$.code").value("CONTEXT_LOCATION_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Destination not found: Atlantis"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.correlationId").value("ctx-404"));
    }

    @Test
    void getSpotContext_invalidWikiLang_returns400ErrorEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/context/spots/3031865")
                        .param("wikiLang", "invalid")
                        .header("X-Correlation-ID", "ctx-400"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Correlation-ID", "ctx-400"))
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.correlationId").value("ctx-400"));
    }

    @Test
    void getEnrichment_coordinatesBindAndInvalidLatReturns400() throws Exception {
        ContextEnrichmentResponse response = new ContextEnrichmentResponse(
                new GeoLocation("Berlin Hbf", 52.52498, 13.369114, "DE", null, "Europe/Berlin"),
                new WeatherSummary("Europe/Berlin", "Cloudy", 10, 4.0, false, null, List.of()),
                List.of(),
                null,
                ServiceStatus.COMPLETE,
                List.of()
        );
        when(contextEnrichmentService.enrich(
                "Berlin Hbf", LocalDate.of(2026, 12, 23), TravelMode.WALK_TRANSIT, "en", null, null,
                52.52498, 13.369114, "DE", "Europe/Berlin"))
                .thenReturn(response);

        mockMvc.perform(get("/api/v1/context/enrichment")
                        .param("destination", "Berlin Hbf")
                        .param("date", "2026-12-23")
                        .param("lat", "52.52498")
                        .param("lon", "13.369114")
                        .param("countryCode", "DE")
                        .param("timezone", "Europe/Berlin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.location.lat").value(52.52498));

        mockMvc.perform(get("/api/v1/context/enrichment")
                        .param("destination", "Berlin Hbf")
                        .param("date", "2026-12-23")
                        .param("lat", "999")
                        .param("lon", "13.369114"))
                .andExpect(status().isBadRequest());
    }
}
