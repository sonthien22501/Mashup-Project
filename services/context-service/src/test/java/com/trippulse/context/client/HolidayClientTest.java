package com.trippulse.context.client;

import com.trippulse.context.dto.HolidayInfo;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HolidayClientTest {

    private static final String SAMPLE_DE_2026 = """
            [
              {
                "date": "2026-01-06",
                "localName": "Heilige Drei Könige",
                "name": "Epiphany",
                "countryCode": "DE",
                "global": false,
                "counties": ["DE-BW", "DE-BY", "DE-ST"]
              },
              {
                "date": "2026-12-25",
                "localName": "Erster Weihnachtstag",
                "name": "Christmas Day",
                "countryCode": "DE",
                "global": true,
                "counties": null
              }
            ]
            """;

    @Test
    void findHoliday_nationalHoliday_returnsHolidayInfoWithAdvisory() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HolidayClient client = new HolidayClient(builder.build(), "https://nager.example.test");

        server.expect(requestTo("https://nager.example.test/api/v3/PublicHolidays/2026/DE"))
                .andRespond(withSuccess(SAMPLE_DE_2026, MediaType.APPLICATION_JSON));

        Optional<HolidayInfo> result = client.findHoliday("DE", LocalDate.of(2026, 12, 25));

        assertThat(result).isPresent();
        HolidayInfo info = result.get();
        assertThat(info.date()).isEqualTo(LocalDate.of(2026, 12, 25));
        assertThat(info.name()).isEqualTo("Christmas Day");
        assertThat(info.localName()).isEqualTo("Erster Weihnachtstag");
        assertThat(info.countryCode()).isEqualTo("DE");
        assertThat(info.global()).isTrue();
        assertThat(info.advisory()).contains("Christmas Day").contains("Erster Weihnachtstag");
        server.verify();
    }

    @Test
    void findHoliday_regionalHoliday_includesRegionalWording() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HolidayClient client = new HolidayClient(builder.build(), "https://nager.example.test");

        server.expect(requestTo("https://nager.example.test/api/v3/PublicHolidays/2026/DE"))
                .andRespond(withSuccess(SAMPLE_DE_2026, MediaType.APPLICATION_JSON));

        Optional<HolidayInfo> result = client.findHoliday("DE", LocalDate.of(2026, 1, 6));

        assertThat(result).isPresent();
        HolidayInfo info = result.get();
        assertThat(info.global()).isFalse();
        assertThat(info.counties()).containsExactly("DE-BW", "DE-BY", "DE-ST");
        assertThat(info.advisory().toLowerCase()).contains("regional");
        server.verify();
    }

    @Test
    void findHoliday_nonHolidayDate_returnsEmptyAndCachesYear() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HolidayClient client = new HolidayClient(builder.build(), "https://nager.example.test");

        // Expect only ONE HTTP call for two lookups in the same (country, year)
        server.expect(requestTo("https://nager.example.test/api/v3/PublicHolidays/2026/DE"))
                .andRespond(withSuccess(SAMPLE_DE_2026, MediaType.APPLICATION_JSON));

        assertThat(client.findHoliday("DE", LocalDate.of(2026, 6, 15))).isEmpty();
        assertThat(client.findHoliday("DE", LocalDate.of(2026, 12, 25))).isPresent();
        server.verify();
    }

    @Test
    void findHoliday_upstreamServiceUnavailable_propagatesExceptionForCircuitBreaker() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HolidayClient client = new HolidayClient(builder.build(), "https://nager.example.test");

        server.expect(requestTo("https://nager.example.test/api/v3/PublicHolidays/2026/DE"))
                .andRespond(withServiceUnavailable());

        assertThatThrownBy(() -> client.findHoliday("DE", LocalDate.of(2026, 12, 25)))
                .isInstanceOf(HttpServerErrorException.ServiceUnavailable.class);
        server.verify();
    }

    @Test
    void findHoliday_skipsMalformedDateEntryAndReturnsValidHolidays() {
        String payloadWithBadDate = """
                [
                  {
                    "date": "not-a-date",
                    "localName": "Broken",
                    "name": "Broken",
                    "countryCode": "DE",
                    "global": true
                  },
                  {
                    "date": "2026-12-25",
                    "localName": "Erster Weihnachtstag",
                    "name": "Christmas Day",
                    "countryCode": "DE",
                    "global": true,
                    "counties": null
                  }
                ]
                """;
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        HolidayClient client = new HolidayClient(builder.build(), "https://nager.example.test");

        server.expect(requestTo("https://nager.example.test/api/v3/PublicHolidays/2026/DE"))
                .andRespond(withSuccess(payloadWithBadDate, MediaType.APPLICATION_JSON));

        Optional<HolidayInfo> result = client.findHoliday("DE", LocalDate.of(2026, 12, 25));

        assertThat(result).isPresent();
        assertThat(result.get().name()).isEqualTo("Christmas Day");
        server.verify();
    }
}
