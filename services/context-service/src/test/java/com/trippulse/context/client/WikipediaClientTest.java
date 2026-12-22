package com.trippulse.context.client;

import com.trippulse.context.dto.Place;
import com.trippulse.context.dto.PlaceCategory;
import com.trippulse.context.dto.SpotContextResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WikipediaClientTest {

    @Test
    void fetchNearbyPlaces_http200TooBusyError_throwsWikipediaDegradedException() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        WikipediaClient client = new WikipediaClient(builder.build());

        server.expect(requestTo(containsString("de.wikipedia.org/w/api.php")))
                .andRespond(withSuccess(
                        "{\"error\":{\"code\":\"cirrussearch-too-busy-error\",\"info\":\"Too busy\"}}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchNearbyPlaces("de", 51.9, 10.4, 3000, 10))
                .isInstanceOf(WikipediaDegradedException.class)
                .hasMessageContaining("cirrussearch-too-busy-error");
        server.verify();
    }

    @Test
    void fetchSpotDetail_noLangLinks_returnsLocalExtractWithHasTargetLangFalse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        WikipediaClient client = new WikipediaClient(builder.build());

        String payload = """
                {
                  "query": {
                    "pages": {
                      "3031865": {
                        "pageid": 3031865,
                        "title": "Großes Heiliges Kreuz",
                        "extract": "Das Bauwerk Großes Heiliges Kreuz in Goslar wurde 1254 als Hospiz errichtet.",
                        "thumbnail": {"source": "https://upload.wikimedia.org/example.jpg"},
                        "fullurl": "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz"
                      }
                    }
                  }
                }
                """;
        server.expect(requestTo(containsString("de.wikipedia.org/w/api.php")))
                .andRespond(withSuccess(payload, MediaType.APPLICATION_JSON));

        SpotContextResponse spot = client.fetchSpotDetail("de", 3031865L, "en");

        assertThat(spot.pageId()).isEqualTo(3031865L);
        assertThat(spot.wikiLang()).isEqualTo("de");
        assertThat(spot.targetLang()).isEqualTo("en");
        assertThat(spot.hasTargetLangArticle()).isFalse();
        assertThat(spot.extract()).contains("1254");
        assertThat(spot.thumbnailUrl()).isEqualTo("https://upload.wikimedia.org/example.jpg");
        assertThat(spot.sourceUrl()).isEqualTo("https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz");
        server.verify();
    }

    @Test
    void fetchNearbyPlaces_excludesShoppingMallsFromMuseumCategory() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        WikipediaClient client = new WikipediaClient(builder.build());

        String geoJson = """
                {
                  "query": {
                    "geosearch": [
                      {"pageid": 1, "title": "Ernst-August-Galerie", "dist": 100.0},
                      {"pageid": 2, "title": "Landesmuseum Hannover", "dist": 500.0},
                      {"pageid": 3, "title": "Gemäldegalerie Alte Meister", "dist": 700.0}
                    ]
                  }
                }
                """;
        String summaryJson = """
                {
                  "query": {
                    "pages": {
                      "1": {
                        "pageid": 1,
                        "title": "Ernst-August-Galerie",
                        "extract": "Die Ernst-August-Galerie ist ein Einkaufszentrum direkt am Hauptbahnhof Hannover.",
                        "coordinates": [{"lat": 52.376, "lon": 9.740}]
                      },
                      "2": {
                        "pageid": 2,
                        "title": "Landesmuseum Hannover",
                        "extract": "Das Niedersächsische Landesmuseum Hannover ist ein großes Mehrspartenmuseum.",
                        "coordinates": [{"lat": 52.365, "lon": 9.740}]
                      },
                      "3": {
                        "pageid": 3,
                        "title": "Gemäldegalerie Alte Meister",
                        "extract": "Die Gemäldegalerie zeigt europäische Malerei.",
                        "coordinates": [{"lat": 52.364, "lon": 9.741}]
                      }
                    }
                  }
                }
                """;
        server.expect(requestTo(containsString("list=geosearch")))
                .andRespond(withSuccess(geoJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("prop=extracts")))
                .andRespond(withSuccess(summaryJson, MediaType.APPLICATION_JSON));

        List<Place> places = client.fetchNearbyPlaces("de", 52.376, 9.741, 3000, 10);

        assertThat(places).hasSize(3);
        assertThat(places).filteredOn(p -> p.name().equals("Ernst-August-Galerie"))
                .extracting(Place::category).containsExactly(PlaceCategory.SIGHT);
        assertThat(places).filteredOn(p -> p.name().equals("Landesmuseum Hannover"))
                .extracting(Place::category).containsExactly(PlaceCategory.MUSEUM);
        assertThat(places).filteredOn(p -> p.name().equals("Gemäldegalerie Alte Meister"))
                .extracting(Place::category).containsExactly(PlaceCategory.MUSEUM);
        server.verify();
    }
}
