package com.trippulse.context.client;

import com.trippulse.context.dto.Place;
import com.trippulse.context.dto.PlaceCategory;
import com.trippulse.context.dto.PlaceSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PlacesClientTest {

    @Test
    void fetchPlaces_geoapifyRichMetadata_mapsAddressPhoneDietaryAndFacilities() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient clientRest = builder.build();
        PlacesClient client = new PlacesClient(
                clientRest,
                clientRest,
                "https://overpass.example.test",
                "https://geoapify.example.test",
                "test-key"
        );

        String geoapifyJson = """
                {
                  "features": [
                    {
                      "properties": {
                        "place_id": "abc123",
                        "name": "Brauhaus Goslar",
                        "lat": 51.905,
                        "lon": 10.428,
                        "categories": ["catering", "catering.restaurant"],
                        "address_line1": "Brauhaus Goslar",
                        "address_line2": "Marktstraße 45, 38640 Goslar, Germany",
                        "formatted": "Brauhaus Goslar, Marktstraße 45, 38640 Goslar, Germany",
                        "website": "https://brauhaus-goslar.de",
                        "opening_hours": "Mo-Su 11:30-22:00",
                        "contact": {
                          "phone": "+49 5321 68980"
                        },
                        "catering": {
                          "cuisine": "german;regional",
                          "diet": {
                            "vegetarian": true,
                            "vegan": false,
                            "gluten_free": true
                          }
                        },
                        "facilities": {
                          "outdoor_seating": true,
                          "wheelchair": true
                        }
                      }
                    }
                  ]
                }
                """;

        server.expect(requestTo(containsString("categories=entertainment.museum")))
                .andExpect(requestTo(containsString("bias=proximity:")))
                .andRespond(withSuccess("{\"features\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("categories=catering.restaurant,catering.cafe")))
                .andExpect(requestTo(containsString("bias=proximity:")))
                .andRespond(withSuccess(geoapifyJson, MediaType.APPLICATION_JSON));

        List<Place> places = client.fetchPlaces(51.90425, 10.42766, 3000);

        assertThat(places).hasSize(1);
        Place place = places.get(0);
        assertThat(place.source()).isEqualTo(PlaceSource.GEOAPIFY);
        assertThat(place.category()).isEqualTo(PlaceCategory.RESTAURANT);
        assertThat(place.address()).isEqualTo("Marktstraße 45, 38640 Goslar, Germany");
        assertThat(place.phone()).isEqualTo("+49 5321 68980");
        assertThat(place.dietaryOptions()).containsExactly("Vegetarian", "Gluten-free");
        assertThat(place.facilities()).containsExactly("Outdoor seating", "Wheelchair accessible");
        server.verify();
    }

    @Test
    void fetchPlaces_geoapifySplitsMuseumsAndDiningAndDeduplicates() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient clientRest = builder.build();
        PlacesClient client = new PlacesClient(
                clientRest,
                clientRest,
                "https://overpass.example.test",
                "https://geoapify.example.test",
                "test-key"
        );

        String museumsJson = """
                {
                  "features": [
                    {
                      "properties": {
                        "place_id": "mus-1",
                        "name": "Sprengel Museum Hannover",
                        "lat": 52.3629,
                        "lon": 9.7400,
                        "categories": ["entertainment", "entertainment.museum"]
                      }
                    }
                  ]
                }
                """;
        String diningJson = """
                {
                  "features": [
                    {
                      "properties": {
                        "place_id": "mus-1",
                        "name": "Sprengel Museum Hannover",
                        "lat": 52.3629,
                        "lon": 9.7400,
                        "categories": ["entertainment", "entertainment.museum"]
                      }
                    },
                    {
                      "properties": {
                        "place_id": "rest-1",
                        "name": "Brauhaus Ernst August",
                        "lat": 52.3712,
                        "lon": 9.7341,
                        "categories": ["catering", "catering.restaurant"]
                      }
                    }
                  ]
                }
                """;

        server.expect(requestTo(containsString("categories=entertainment.museum")))
                .andExpect(requestTo(containsString("limit=8")))
                .andExpect(requestTo(containsString("bias=proximity:")))
                .andRespond(withSuccess(museumsJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("categories=catering.restaurant,catering.cafe")))
                .andExpect(requestTo(containsString("limit=10")))
                .andExpect(requestTo(containsString("bias=proximity:")))
                .andRespond(withSuccess(diningJson, MediaType.APPLICATION_JSON));

        List<Place> places = client.fetchPlaces(52.3767, 9.7410, 3000);

        assertThat(places).hasSize(2);
        assertThat(places).extracting(Place::category)
                .containsExactlyInAnyOrder(PlaceCategory.MUSEUM, PlaceCategory.RESTAURANT);
        server.verify();
    }
}
