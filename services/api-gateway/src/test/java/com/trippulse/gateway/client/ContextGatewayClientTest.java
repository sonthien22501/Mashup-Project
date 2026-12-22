package com.trippulse.gateway.client;

import com.trippulse.gateway.dto.TravelMode;
import com.trippulse.gateway.service.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class ContextGatewayClientTest {

    @Test
    void getEnrichment_on404_throwsResourceNotFoundException() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://context.example.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ContextGatewayClient client = new ContextGatewayClient(builder.build());

        server.expect(requestTo(containsString("/api/v1/context/enrichment")))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.getEnrichment(
                "Berlin Hbf", LocalDate.of(2026, 12, 23),
                TravelMode.WALK_TRANSIT, "en", null, null, null, null, "corr-404"))
                .isInstanceOf(ResourceNotFoundException.class);
        server.verify();
    }
}
