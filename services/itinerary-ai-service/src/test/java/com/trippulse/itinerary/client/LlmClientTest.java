package com.trippulse.itinerary.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LlmClientTest {

    @Test
    void completeJson_upstreamServerError_propagatesExceptionForResilience4j() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LlmClient client = new LlmClient(
                builder.build(),
                new ObjectMapper(),
                "https://llm.example.test/v1",
                "test-key",
                "test-model",
                false
        );

        server.expect(requestTo(containsString("https://llm.example.test/v1/chat/completions")))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.completeJson("sys", "user"))
                .isInstanceOf(HttpServerErrorException.class);
        server.verify();
    }

    @Test
    void completeJson_invalidJsonResponse_wrapsJsonProcessingExceptionInIllegalStateException() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LlmClient client = new LlmClient(
                builder.build(),
                new ObjectMapper(),
                "https://llm.example.test/v1",
                "test-key",
                "test-model",
                false
        );

        server.expect(requestTo(containsString("https://llm.example.test/v1/chat/completions")))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.completeJson("sys", "user"))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(JsonProcessingException.class);
        server.verify();
    }
}
