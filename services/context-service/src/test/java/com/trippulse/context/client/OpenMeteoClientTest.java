package com.trippulse.context.client;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

class OpenMeteoClientTest {

    @Test
    void fetchForecast_upstreamServerError_propagatesExceptionForResilience4j() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenMeteoClient client = new OpenMeteoClient(
                builder.build(),
                "https://geocoding.example.test",
                "https://forecast.example.test"
        );

        server.expect(requestTo(containsString("https://forecast.example.test/v1/forecast")))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.fetchForecast(51.9, 10.4, LocalDate.of(2026, 12, 10), "Europe/Berlin"))
                .isInstanceOf(HttpServerErrorException.class);
        server.verify();
    }
}
