package com.trippulse.context.client;

import com.trippulse.context.dto.SpotContextResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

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
}
