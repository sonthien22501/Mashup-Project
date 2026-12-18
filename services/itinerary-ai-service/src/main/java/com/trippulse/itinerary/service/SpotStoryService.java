package com.trippulse.itinerary.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trippulse.itinerary.client.LlmClient;
import com.trippulse.itinerary.dto.GenerationMode;
import com.trippulse.itinerary.dto.ServiceStatus;
import com.trippulse.itinerary.dto.ServiceWarning;
import com.trippulse.itinerary.dto.SpotStoryRequest;
import com.trippulse.itinerary.dto.SpotStoryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Service
public class SpotStoryService {

    private static final Logger log = LoggerFactory.getLogger(SpotStoryService.class);
    private static final String SERVICE_NAME = "itinerary-ai-service";

    private final LlmClient llmClient;
    private final ObjectMapper objectMapper;

    public SpotStoryService(LlmClient llmClient, ObjectMapper objectMapper) {
        this.llmClient = llmClient;
        this.objectMapper = objectMapper;
    }

    public SpotStoryResponse generateStory(SpotStoryRequest request) {
        String groundedSource = request.wikiLang() + ".wikipedia.org";
        String systemPrompt = """
                You are TripPulse Spot Storyteller.
                Use ONLY facts from the provided Wikipedia extract; never invent external facts.
                Translate and summarize into the requested targetLang.
                Return ONLY valid JSON:
                {"whyFamous": string, "historyHighlights": [string, ...], "visitorTip": string|null}
                """;
        String userPrompt = String.format(
                "Title: %s%nSource language: %s%nTarget language: %s%nExtract:%n%s",
                request.title(), request.wikiLang(), request.targetLang(), request.extract()
        );

        Optional<String> rawJson;
        try {
            rawJson = llmClient.completeJson(systemPrompt, userPrompt);
        } catch (RuntimeException ex) {
            log.warn("LLM spot story completion failed; falling back to extract summary: {}", ex.getMessage());
            return buildDeterministicFallback(request, groundedSource);
        }
        if (rawJson.isPresent()) {
            Optional<StoryDraft> parsed = parseStoryDraft(rawJson.get());
            if (parsed.isPresent()) {
                StoryDraft draft = parsed.get();
                return new SpotStoryResponse(
                        request.pageId(),
                        request.title(),
                        request.wikiLang(),
                        request.targetLang(),
                        request.thumbnailUrl(),
                        request.sourceUrl(),
                        draft.whyFamous(),
                        draft.historyHighlights(),
                        draft.visitorTip(),
                        groundedSource,
                        GenerationMode.LLM,
                        false,
                        ServiceStatus.COMPLETE,
                        List.of()
                );
            }
        }

        return buildDeterministicFallback(request, groundedSource);
    }

    private Optional<StoryDraft> parseStoryDraft(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            String whyFamous = root.path("whyFamous").asText("").trim();
            JsonNode highlightsNode = root.path("historyHighlights");
            List<String> highlights = new ArrayList<>();
            if (highlightsNode.isArray()) {
                for (JsonNode item : highlightsNode) {
                    String text = item.asText("").trim();
                    if (!text.isBlank()) {
                        highlights.add(text);
                    }
                }
            }
            if (whyFamous.isBlank() || highlights.isEmpty()) {
                return Optional.empty();
            }
            String visitorTip = root.path("visitorTip").isNull() ? null : root.path("visitorTip").asText(null);
            return Optional.of(new StoryDraft(whyFamous, highlights, visitorTip));
        } catch (Exception ex) {
            log.warn("Failed to parse LLM Spot Story JSON: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private SpotStoryResponse buildDeterministicFallback(SpotStoryRequest request, String groundedSource) {
        List<String> sentences = Arrays.stream(request.extract().trim().split("(?<=[.!?])\\s+"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();

        String whyFamous = sentences.isEmpty() ? request.extract().trim() : sentences.get(0);
        List<String> highlights = sentences.size() > 1
                ? sentences.subList(1, Math.min(sentences.size(), 4))
                : List.of(whyFamous);

        return new SpotStoryResponse(
                request.pageId(),
                request.title(),
                request.wikiLang(),
                request.targetLang(),
                request.thumbnailUrl(),
                request.sourceUrl(),
                whyFamous,
                highlights,
                null,
                groundedSource,
                GenerationMode.DETERMINISTIC_FALLBACK,
                true,
                ServiceStatus.PARTIAL,
                List.of(new ServiceWarning(
                        SERVICE_NAME,
                        "SPOT_STORY_FALLBACK_USED",
                        "LLM unavailable; returned grounded Wikipedia extract summary.",
                        true
                ))
        );
    }

    private record StoryDraft(
            String whyFamous,
            List<String> historyHighlights,
            String visitorTip
    ) {
    }
}
