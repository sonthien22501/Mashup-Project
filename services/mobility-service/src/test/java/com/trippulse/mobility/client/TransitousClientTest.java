package com.trippulse.mobility.client;

import com.trippulse.mobility.client.TransitousDtos.TransitousPlanResponse;
import com.trippulse.mobility.dto.TransitFilter;
import com.trippulse.mobility.dto.TravelMode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TransitousClientTest {

    @Test
    void geocode_omitsStopOnlyTypeFilterToReturnStopsAndPlaces() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://transitous.example.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TransitousClient client = new TransitousClient(builder.build());

        server.expect(requestTo(containsString("/api/v1/geocode")))
                .andExpect(requestTo(not(containsString("type=STOP"))))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.geocode("Berlin Kreuzberg")).isEmpty();
        server.verify();
    }

    @Test
    void plan_regionalOnly_sendsRegionalTransitModes() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://transitous.example.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TransitousClient client = new TransitousClient(builder.build());

        server.expect(requestTo(containsString("/api/v1/plan")))
                .andExpect(requestTo(containsString("transitModes=REGIONAL_FAST_RAIL,REGIONAL_RAIL,SUBURBAN,SUBWAY,TRAM,BUS,FERRY")))
                .andRespond(withSuccess("{\"itineraries\":[]}", MediaType.APPLICATION_JSON));

        TransitousPlanResponse response = client.plan(
                "origin-1", "dest-1", "2026-12-23T07:00:00Z", TravelMode.WALK_TRANSIT, TransitFilter.REGIONAL_ONLY);

        assertThat(response.itineraries()).isEmpty();
        server.verify();
    }

    @Test
    void plan_all_omitsTransitModesFilter() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://transitous.example.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TransitousClient client = new TransitousClient(builder.build());

        server.expect(requestTo(containsString("/api/v1/plan")))
                .andExpect(requestTo(not(containsString("transitModes="))))
                .andRespond(withSuccess("{\"itineraries\":[]}", MediaType.APPLICATION_JSON));

        TransitousPlanResponse response = client.plan(
                "origin-1", "dest-1", "2026-12-23T07:00:00Z", TravelMode.WALK_TRANSIT, TransitFilter.ALL);

        assertThat(response.itineraries()).isEmpty();
        server.verify();
    }
}
