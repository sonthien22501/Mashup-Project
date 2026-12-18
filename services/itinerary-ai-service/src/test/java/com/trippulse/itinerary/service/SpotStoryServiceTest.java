package com.trippulse.itinerary.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trippulse.itinerary.client.LlmClient;
import com.trippulse.itinerary.dto.GenerationMode;
import com.trippulse.itinerary.dto.ServiceStatus;
import com.trippulse.itinerary.dto.SpotStoryRequest;
import com.trippulse.itinerary.dto.SpotStoryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SpotStoryServiceTest {

    @Mock
    private LlmClient llmClient;

    private SpotStoryService spotStoryService;

    @BeforeEach
    void setUp() {
        spotStoryService = new SpotStoryService(llmClient, new ObjectMapper());
    }

    @Test
    void generateStory_whenLlmSucceeds_returnsGroundedStory() {
        SpotStoryRequest request = new SpotStoryRequest(
                3031865L,
                "Großes Heiliges Kreuz",
                "de",
                "en",
                "Das Große Heilige Kreuz in Goslar wurde 1254 als Hospital gegründet. Es diente Pilgern und Bedürftigen als Unterkunft. Heute beherbergt es Kunsthandwerker.",
                "https://upload.wikimedia.org/example.jpg",
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz"
        );

        String llmJson = """
                {
                  "whyFamous": "Founded in 1254 as a medieval hospice in Goslar.",
                  "historyHighlights": [
                    "Established in 1254 to shelter pilgrims and those in need.",
                    "Today houses local artisan workshops."
                  ],
                  "visitorTip": "Visit the courtyard to browse the artisan workshops."
                }
                """;
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(llmJson));

        SpotStoryResponse response = spotStoryService.generateStory(request);

        assertThat(response.generationMode()).isEqualTo(GenerationMode.LLM);
        assertThat(response.fallbackUsed()).isFalse();
        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.groundedSource()).isEqualTo("de.wikipedia.org");
        assertThat(response.whyFamous()).contains("1254");
        assertThat(response.historyHighlights()).hasSize(2);
        assertThat(response.warnings()).isEmpty();
    }

    @Test
    void generateStory_whenLlmDisabledOrFails_returnsDeterministicExtractFallback() {
        SpotStoryRequest request = new SpotStoryRequest(
                3031865L,
                "Großes Heiliges Kreuz",
                "de",
                "en",
                "Das Große Heilige Kreuz in Goslar wurde 1254 als Hospital gegründet. Es diente Pilgern und Bedürftigen als Unterkunft. Heute beherbergt es Kunsthandwerker.",
                null,
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz"
        );

        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());

        SpotStoryResponse response = spotStoryService.generateStory(request);

        assertThat(response.generationMode()).isEqualTo(GenerationMode.DETERMINISTIC_FALLBACK);
        assertThat(response.fallbackUsed()).isTrue();
        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.groundedSource()).isEqualTo("de.wikipedia.org");
        assertThat(response.whyFamous()).contains("1254");
        assertThat(response.historyHighlights()).isNotEmpty();
        assertThat(response.warnings()).anyMatch(w -> w.fallbackUsed());
    }
}
