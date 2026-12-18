package com.trippulse.itinerary.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class LlmClient {

    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final boolean fallbackOnly;

    public LlmClient(
            RestClient llmRestClient,
            ObjectMapper objectMapper,
            @Value("${trippulse.llm.base-url:https://generativelanguage.googleapis.com/v1beta/openai}") String baseUrl,
            @Value("${trippulse.llm.api-key:}") String apiKey,
            @Value("${trippulse.llm.model:gemini-2.0-flash}") String model,
            @Value("${trippulse.llm.fallback-only:false}") boolean fallbackOnly
    ) {
        this.restClient = llmRestClient;
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.fallbackOnly = fallbackOnly;
    }

    @CircuitBreaker(name = "llm", fallbackMethod = "completeJsonFallback")
    @Retry(name = "llm")
    public Optional<String> completeJson(String systemPrompt, String userPrompt) {
        if (fallbackOnly || apiKey.isBlank()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> payload = Map.of(
                    "model", model,
                    "temperature", 0.2,
                    "response_format", Map.of("type", "json_object"),
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userPrompt)
                    )
            );
            String raw = restClient.post()
                    .uri(baseUrl + "/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(raw);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.isNull() || content.asText().isBlank()) {
                return Optional.empty();
            }
            return Optional.of(stripMarkdownFence(content.asText()));
        } catch (Exception ex) {
            log.warn("LLM completion failed; falling back to deterministic generator: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    @SuppressWarnings("unused")
    private Optional<String> completeJsonFallback(String systemPrompt, String userPrompt, Throwable ex) {
        log.warn("LLM circuit breaker fallback triggered: {}", ex.getMessage());
        return Optional.empty();
    }

    private String stripMarkdownFence(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }
}
