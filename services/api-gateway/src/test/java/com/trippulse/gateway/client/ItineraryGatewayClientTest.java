package com.trippulse.gateway.client;

import com.trippulse.gateway.service.ResourceNotFoundException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class ItineraryGatewayClientTest {

    @Test
    void deleteById_on404_throwsResourceNotFoundException() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://itinerary.example.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ItineraryGatewayClient client = new ItineraryGatewayClient(builder.build());
        UUID tripId = UUID.randomUUID();

        server.expect(requestTo(containsString("/api/v1/itineraries/" + tripId)))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.deleteById(tripId, "corr-del-404"))
                .isInstanceOf(ResourceNotFoundException.class);
        server.verify();
    }

    @Test
    void deleteById_hasCircuitBreakerWithoutRetry() throws NoSuchMethodException {
        Method deleteMethod = ItineraryGatewayClient.class.getMethod("deleteById", UUID.class, String.class);

        assertThat(deleteMethod.getAnnotation(CircuitBreaker.class)).isNotNull();
        assertThat(deleteMethod.getAnnotation(Retry.class)).isNull();
    }
}
