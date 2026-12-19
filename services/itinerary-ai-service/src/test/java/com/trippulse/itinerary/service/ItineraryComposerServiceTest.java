package com.trippulse.itinerary.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.trippulse.itinerary.client.LlmClient;
import com.trippulse.itinerary.dto.ComposeItineraryRequest;
import com.trippulse.itinerary.dto.GenerationMode;
import com.trippulse.itinerary.dto.ItineraryResponse;
import com.trippulse.itinerary.dto.PlaceCandidate;
import com.trippulse.itinerary.dto.PlaceCategory;
import com.trippulse.itinerary.dto.ServiceStatus;
import com.trippulse.itinerary.dto.TravelMode;
import com.trippulse.itinerary.dto.WeatherSnapshot;
import com.trippulse.itinerary.entity.ItineraryEntity;
import com.trippulse.itinerary.repository.ItineraryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ItineraryComposerServiceTest {

    @Mock
    private LlmClient llmClient;

    @Mock
    private ItineraryRepository itineraryRepository;

    private ItineraryComposerService composerService;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        DeterministicItineraryFallback fallback = new DeterministicItineraryFallback();
        composerService = new ItineraryComposerService(llmClient, fallback, itineraryRepository, objectMapper);
    }

    @Test
    void compose_whenLlmReturnsValidJson_persistsAndReturnsLlmItinerary() {
        ComposeItineraryRequest request = new ComposeItineraryRequest(
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "Europe/Berlin",
                "DE",
                "09:00",
                "18:00",
                TravelMode.WALK_TRANSIT,
                "en",
                45.0,
                List.of("history", "cafe"),
                null,
                new WeatherSnapshot("Europe/Berlin", 20, false, "Partly cloudy"),
                List.of(
                        new PlaceCandidate("wiki-de-1", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM, 51.9028, 10.4256, true, "Imperial palace", 10.0),
                        new PlaceCandidate("overpass-2", "Cafe Markt", PlaceCategory.CAFE, 51.9059, 10.4290, true, "Historic cafe", 12.0)
                )
        );

        String llmJson = """
                {
                  "summary": "Historic day trip in Goslar within your 45 EUR budget.",
                  "weatherAdvisory": null,
                  "bikeAdvisory": null,
                  "items": [
                    {
                      "placeId": "wiki-de-1",
                      "title": "Kaiserpfalz Goslar",
                      "category": "MUSEUM",
                      "startTime": "10:00",
                      "endTime": "11:30",
                      "estimatedCostEur": 10.0,
                      "indoor": true,
                      "rationale": "Iconic imperial palace."
                    },
                    {
                      "placeId": "overpass-2",
                      "title": "Cafe Markt",
                      "category": "CAFE",
                      "startTime": "12:00",
                      "endTime": "13:00",
                      "estimatedCostEur": 12.0,
                      "indoor": true,
                      "rationale": "Warm lunch stop."
                    }
                  ]
                }
                """;

        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(llmJson));
        when(itineraryRepository.save(any(ItineraryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ItineraryResponse response = composerService.compose(request);

        assertThat(response.generationMode()).isEqualTo(GenerationMode.LLM);
        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.totalEstimatedCostEur()).isLessThanOrEqualTo(request.budgetEur());
        assertThat(response.items()).hasSize(2);
        assertThat(response.warnings()).isEmpty();

        ArgumentCaptor<ItineraryEntity> captor = ArgumentCaptor.forClass(ItineraryEntity.class);
        verify(itineraryRepository).save(captor.capture());
        assertThat(captor.getValue().getTripId()).isEqualTo(response.tripId());
    }

    @Test
    void compose_whenLlmFailsWithRainAndBike_usesDeterministicFallbackPrioritizingIndoor() {
        ComposeItineraryRequest request = new ComposeItineraryRequest(
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "Europe/Berlin",
                "DE",
                "09:00",
                "16:00",
                TravelMode.BIKE_TRANSIT,
                "en",
                25.0,
                List.of("history"),
                null,
                new WeatherSnapshot("Europe/Berlin", 80, true, "Heavy rain"),
                List.of(
                        new PlaceCandidate("outdoor-1", "Marktplatz Fountain", PlaceCategory.SIGHT, 51.906, 10.429, false, "Open square", 0.0),
                        new PlaceCandidate("indoor-1", "Großes Heiliges Kreuz", PlaceCategory.MUSEUM, 51.904, 10.427, true, "Medieval hospice", 8.0),
                        new PlaceCandidate("indoor-2", "Rammelsberg Museum", PlaceCategory.MUSEUM, 51.891, 10.432, true, "UNESCO mine museum", 15.0),
                        new PlaceCandidate("indoor-3", "Expensive Fine Dining", PlaceCategory.RESTAURANT, 51.905, 10.428, true, "Pricey restaurant", 40.0)
                )
        );

        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());
        when(itineraryRepository.save(any(ItineraryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ItineraryResponse response = composerService.compose(request);

        assertThat(response.generationMode()).isEqualTo(GenerationMode.DETERMINISTIC_FALLBACK);
        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.totalEstimatedCostEur()).isLessThanOrEqualTo(25.0);
        assertThat(response.items()).isNotEmpty();
        assertThat(response.items().get(0).indoor()).isTrue();
        assertThat(response.weatherAdvisory()).isNotBlank();
        assertThat(response.bikeAdvisory()).isNotBlank();
        assertThat(response.warnings()).anyMatch(w ->
                "itinerary-ai-service".equals(w.service())
                        && "LLM_FALLBACK_USED".equals(w.code())
                        && w.fallbackUsed());
        verify(itineraryRepository).save(any(ItineraryEntity.class));
    }

    @Test
    void compose_whenLlmThrowsRuntimeException_fallsBackCleanly() {
        ComposeItineraryRequest request = new ComposeItineraryRequest(
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "Europe/Berlin",
                "DE",
                "09:00",
                "16:00",
                TravelMode.WALK_TRANSIT,
                "en",
                25.0,
                List.of("history"),
                null,
                new WeatherSnapshot("Europe/Berlin", 20, false, "Partly cloudy"),
                List.of(
                        new PlaceCandidate("indoor-1", "Großes Heiliges Kreuz", PlaceCategory.MUSEUM, 51.904, 10.427, true, "Medieval hospice", 8.0)
                )
        );

        when(llmClient.completeJson(anyString(), anyString()))
                .thenThrow(new IllegalStateException("LLM proxy bypassed"));
        when(itineraryRepository.save(any(ItineraryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ItineraryResponse response = composerService.compose(request);

        assertThat(response.generationMode()).isEqualTo(GenerationMode.DETERMINISTIC_FALLBACK);
        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.warnings()).anyMatch(w ->
                "itinerary-ai-service".equals(w.service())
                        && "LLM_FALLBACK_USED".equals(w.code())
                        && w.fallbackUsed());
        verify(itineraryRepository).save(any(ItineraryEntity.class));
    }

    @Test
    void compose_whenLlmInventsPlaceId_rejectsAndFallsBackToRealPlaces() {
        ComposeItineraryRequest request = new ComposeItineraryRequest(
                "Hildesheim",
                "Goslar",
                LocalDate.of(2026, 12, 10),
                "Europe/Berlin",
                "DE",
                "09:00",
                "16:00",
                TravelMode.WALK_TRANSIT,
                "en",
                30.0,
                List.of("history"),
                null,
                new WeatherSnapshot("Europe/Berlin", 20, false, "Partly cloudy"),
                List.of(
                        new PlaceCandidate("wiki-de-1", "Kaiserpfalz Goslar", PlaceCategory.MUSEUM, 51.9028, 10.4256, true, "Imperial palace", 10.0),
                        new PlaceCandidate("overpass-2", "Cafe Markt", PlaceCategory.CAFE, 51.9059, 10.4290, true, "Historic cafe", 12.0)
                )
        );

        String hallucinatedJson = """
                {
                  "summary": "Trip with hallucinated spot.",
                  "weatherAdvisory": null,
                  "bikeAdvisory": null,
                  "items": [
                    {
                      "placeId": "fake-hallucinated-99",
                      "title": "Imaginary Castle",
                      "category": "SIGHT",
                      "startTime": "10:00",
                      "endTime": "11:30",
                      "estimatedCostEur": 5.0,
                      "indoor": false,
                      "rationale": "Made up by LLM."
                    }
                  ]
                }
                """;

        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(hallucinatedJson));
        when(itineraryRepository.save(any(ItineraryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ItineraryResponse response = composerService.compose(request);

        assertThat(response.generationMode()).isEqualTo(GenerationMode.DETERMINISTIC_FALLBACK);
        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.items()).isNotEmpty();
        assertThat(response.items())
                .extracting(item -> item.placeId())
                .containsOnly("wiki-de-1", "overpass-2");
        assertThat(response.warnings()).anyMatch(w ->
                "itinerary-ai-service".equals(w.service())
                        && "LLM_FALLBACK_USED".equals(w.code())
                        && w.fallbackUsed());
        verify(itineraryRepository).save(any(ItineraryEntity.class));
    }

    @Test
    void getByTripId_missingId_throwsNotFoundException() {
        UUID missingId = UUID.randomUUID();
        when(itineraryRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> composerService.getByTripId(missingId))
                .isInstanceOf(ItineraryNotFoundException.class)
                .hasMessageContaining(missingId.toString());
    }
}
