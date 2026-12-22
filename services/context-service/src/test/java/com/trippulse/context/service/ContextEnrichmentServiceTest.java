package com.trippulse.context.service;

import com.trippulse.context.client.HolidayClient;
import com.trippulse.context.client.OpenMeteoClient;
import com.trippulse.context.client.PlacesClient;
import com.trippulse.context.client.PlacesProviderException;
import com.trippulse.context.client.WikipediaClient;
import com.trippulse.context.client.WikipediaDegradedException;
import com.trippulse.context.dto.ContextEnrichmentResponse;
import com.trippulse.context.dto.GeoLocation;
import com.trippulse.context.dto.HolidayInfo;
import com.trippulse.context.dto.HourlyForecast;
import com.trippulse.context.dto.Place;
import com.trippulse.context.dto.PlaceCategory;
import com.trippulse.context.dto.PlaceSource;
import com.trippulse.context.dto.ServiceStatus;
import com.trippulse.context.dto.SpotContextResponse;
import com.trippulse.context.dto.TravelMode;
import com.trippulse.context.dto.WeatherSummary;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContextEnrichmentServiceTest {

    @Mock
    private OpenMeteoClient openMeteoClient;

    @Mock
    private WikipediaClient wikipediaClient;

    @Mock
    private PlacesClient placesClient;

    @Mock
    private HolidayClient holidayClient;

    private ContextEnrichmentService service;

    private static final GeoLocation GOSLAR = new GeoLocation(
            "Goslar", 51.90425, 10.42766, "DE", "Niedersachsen", "Europe/Berlin");

    @BeforeEach
    void setUp() {
        service = new ContextEnrichmentService(openMeteoClient, wikipediaClient, placesClient, holidayClient);
    }

    @Test
    void enrich_bikeTransitHighRain_expandsRadiusAndSetsIndoorAndBikeAdvisory() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        when(openMeteoClient.geocode("Goslar")).thenReturn(Optional.of(GOSLAR));
        when(openMeteoClient.fetchForecast(51.90425, 10.42766, date, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin",
                        "Light rain",
                        88,
                        3.4,
                        false,
                        null,
                        List.of(new HourlyForecast("2026-12-10T09:00", 3.4, 88, 61))
                )));
        Place wikiMuseum = new Place(
                "wiki-de-13568361", "Militärhistorisches Museum der Stadt Goslar",
                PlaceCategory.MUSEUM, 51.9044, 10.4276, 19, true, PlaceSource.WIKIPEDIA,
                13568361L, "de", "Historic museum in Goslar.", null,
                "https://de.wikipedia.org/wiki/Milit%C3%A4rhistorisches_Museum",
                null, null, null, null, null, null
        );
        when(wikipediaClient.fetchNearbyPlaces("de", 51.90425, 10.42766, 6000, 10))
                .thenReturn(List.of(wikiMuseum));
        when(placesClient.fetchPlaces(51.90425, 10.42766, 6000))
                .thenReturn(List.of());

        ContextEnrichmentResponse response = service.enrich(
                "Goslar", date, TravelMode.BIKE_TRANSIT, "en", null, null);

        verify(wikipediaClient).fetchNearbyPlaces("de", 51.90425, 10.42766, 6000, 10);
        verify(placesClient).fetchPlaces(51.90425, 10.42766, 6000);
        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.weather().indoorRecommended()).isTrue();
        assertThat(response.weather().bikeRainAdvisory())
                .isNotBlank()
                .contains("on foot")
                .doesNotContain("WALK_TRANSIT")
                .doesNotContain("BIKE_TRANSIT");
        assertThat(response.places()).hasSize(1);
    }

    @Test
    void enrich_overpassFails_degradesGracefullyToWikipediaWithPartialWarning() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        when(openMeteoClient.geocode("Goslar")).thenReturn(Optional.of(GOSLAR));
        when(openMeteoClient.fetchForecast(51.90425, 10.42766, date, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin", "Clear", 10, 8.0, false, null, List.of())));
        Place wikiPlace = new Place(
                "wiki-de-3031865", "Großes Heiliges Kreuz",
                PlaceCategory.SIGHT, 51.9044, 10.4276, 19, true, PlaceSource.WIKIPEDIA,
                3031865L, "de", "Built in 1254.", null,
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz",
                null, null, null, null, null, null
        );
        when(wikipediaClient.fetchNearbyPlaces("de", 51.90425, 10.42766, 3000, 10))
                .thenReturn(List.of(wikiPlace));
        when(placesClient.fetchPlaces(anyDouble(), anyDouble(), anyInt()))
                .thenThrow(new PlacesProviderException("Overpass API returned 502 Bad Gateway"));

        ContextEnrichmentResponse response = service.enrich(
                "Goslar", date, TravelMode.WALK_TRANSIT, "en", null, null);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.places()).hasSize(1);
        assertThat(response.places().get(0).name()).isEqualTo("Großes Heiliges Kreuz");
        assertThat(response.warnings()).anyMatch(w ->
                w.service().equals("context-service")
                        && w.code().equals("PLACES_PROVIDER_DEGRADED")
                        && w.fallbackUsed());
    }

    @Test
    void enrich_placesCircuitOpen_degradesGracefullyToWikipediaWithPartialWarning() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        when(openMeteoClient.geocode("Goslar")).thenReturn(Optional.of(GOSLAR));
        when(openMeteoClient.fetchForecast(51.90425, 10.42766, date, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin", "Clear", 10, 8.0, false, null, List.of())));
        Place wikiPlace = new Place(
                "wiki-de-3031865", "Großes Heiliges Kreuz",
                PlaceCategory.SIGHT, 51.9044, 10.4276, 19, true, PlaceSource.WIKIPEDIA,
                3031865L, "de", "Built in 1254.", null,
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz",
                null, null, null, null, null, null
        );
        when(wikipediaClient.fetchNearbyPlaces("de", 51.90425, 10.42766, 3000, 10))
                .thenReturn(List.of(wikiPlace));
        when(placesClient.fetchPlaces(anyDouble(), anyDouble(), anyInt()))
                .thenThrow(CallNotPermittedException.createCallNotPermittedException(
                        CircuitBreaker.ofDefaults("places")));

        ContextEnrichmentResponse response = service.enrich(
                "Goslar", date, TravelMode.WALK_TRANSIT, "en", null, null);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.places()).hasSize(1);
        assertThat(response.places().get(0).name()).isEqualTo("Großes Heiliges Kreuz");
        assertThat(response.warnings()).anyMatch(w ->
                w.service().equals("context-service")
                        && w.code().equals("PLACES_PROVIDER_DEGRADED")
                        && w.fallbackUsed());
    }

    @Test
    void enrich_wikipediaReturnsHttp200TooBusyError_handlesWithoutCrash() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        when(openMeteoClient.geocode("Goslar")).thenReturn(Optional.of(GOSLAR));
        when(openMeteoClient.fetchForecast(51.90425, 10.42766, date, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin", "Cloudy", 20, 6.0, false, null, List.of())));
        when(wikipediaClient.fetchNearbyPlaces(eq("de"), anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenThrow(new WikipediaDegradedException("cirrussearch-too-busy-error"));
        when(placesClient.fetchPlaces(anyDouble(), anyDouble(), anyInt())).thenReturn(List.of());

        ContextEnrichmentResponse response = service.enrich(
                "Goslar", date, TravelMode.WALK_TRANSIT, "en", null, null);

        assertThat(response.status()).isEqualTo(ServiceStatus.PARTIAL);
        assertThat(response.places()).isEmpty();
        assertThat(response.warnings()).anyMatch(w ->
                w.service().equals("context-service") && w.code().equals("WIKIPEDIA_DEGRADED"));
    }

    @Test
    void getSpotContext_noTargetLangLink_returnsLocalExtractWithHasTargetLangFalse() {
        SpotContextResponse wikiDetail = new SpotContextResponse(
                3031865L,
                "Großes Heiliges Kreuz",
                "de",
                "en",
                false,
                "Das Bauwerk Großes Heiliges Kreuz in Goslar wurde 1254 als Hospiz errichtet.",
                "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a0/Goslar_Grosses_Heiliges_Kreuz.jpg/400px-Goslar_Grosses_Heiliges_Kreuz.jpg",
                "https://de.wikipedia.org/wiki/Gro%C3%9Fes_Heiliges_Kreuz",
                ServiceStatus.COMPLETE,
                List.of()
        );
        when(wikipediaClient.fetchSpotDetail("de", 3031865L, "en")).thenReturn(wikiDetail);

        SpotContextResponse result = service.getSpotContext(3031865L, "de", "en");

        assertThat(result.hasTargetLangArticle()).isFalse();
        assertThat(result.wikiLang()).isEqualTo("de");
        assertThat(result.targetLang()).isEqualTo("en");
        assertThat(result.extract()).isNotBlank();
        assertThat(result.thumbnailUrl()).isNotBlank();
        assertThat(result.sourceUrl()).contains("de.wikipedia.org");
    }

    @Test
    void enrich_categoryFilter_filtersReturnedPlaces() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        when(openMeteoClient.geocode("Goslar")).thenReturn(Optional.of(GOSLAR));
        when(openMeteoClient.fetchForecast(51.90425, 10.42766, date, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin", "Clear", 0, 12.0, false, null, List.of())));
        Place museum = new Place(
                "wiki-de-1", "Kaiserpfalz Museum", PlaceCategory.MUSEUM,
                51.9, 10.4, 50, true, PlaceSource.WIKIPEDIA, 1L, "de", "Museum", null, null,
                null, null, null, null, null, null);
        Place sight = new Place(
                "wiki-de-2", "Market Square", PlaceCategory.SIGHT,
                51.9, 10.4, 80, false, PlaceSource.WIKIPEDIA, 2L, "de", "Square", null, null,
                null, null, null, null, null, null);
        Place restaurant = new Place(
                "overpass-3", "Brauhaus Goslar", PlaceCategory.RESTAURANT,
                51.9, 10.4, 120, true, PlaceSource.OVERPASS, null, null, null, null, null,
                null, null, null, "german", "11:00-22:00", null);
        when(wikipediaClient.fetchNearbyPlaces("de", 51.90425, 10.42766, 3000, 10))
                .thenReturn(List.of(museum, sight));
        when(placesClient.fetchPlaces(51.90425, 10.42766, 3000))
                .thenReturn(List.of(restaurant));

        ContextEnrichmentResponse response = service.enrich(
                "Goslar", date, TravelMode.WALK_TRANSIT, "en", null, List.of(PlaceCategory.MUSEUM));

        assertThat(response.places()).hasSize(1);
        assertThat(response.places().get(0).category()).isEqualTo(PlaceCategory.MUSEUM);
    }

    @Test
    void enrich_publicHolidayDate_attachesHolidayInfo() {
        LocalDate christmas = LocalDate.of(2026, 12, 25);
        HolidayInfo holiday = new HolidayInfo(
                christmas, "Erster Weihnachtstag", "Christmas Day", "DE", true, null,
                "Public holiday in DE (Christmas Day / Erster Weihnachtstag) — many shops may be closed."
        );
        when(openMeteoClient.geocode("Goslar")).thenReturn(Optional.of(GOSLAR));
        when(openMeteoClient.fetchForecast(51.90425, 10.42766, christmas, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin", "Clear", 10, 2.0, false, null, List.of())));
        when(wikipediaClient.fetchNearbyPlaces("de", 51.90425, 10.42766, 3000, 10))
                .thenReturn(List.of());
        when(placesClient.fetchPlaces(51.90425, 10.42766, 3000)).thenReturn(List.of());
        when(holidayClient.findHoliday("DE", christmas)).thenReturn(Optional.of(holiday));

        ContextEnrichmentResponse response = service.enrich(
                "Goslar", christmas, TravelMode.WALK_TRANSIT, "en", null, null);

        assertThat(response.status()).isEqualTo(ServiceStatus.COMPLETE);
        assertThat(response.holiday()).isEqualTo(holiday);
    }

    @Test
    void enrich_withExplicitCoordinates_skipsGeocodeAndSortsPlacesByDistance() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        when(openMeteoClient.fetchForecast(52.52498, 13.369114, date, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin", "Cloudy", 20, 4.0, false, null, List.of())));
        Place far = new Place(
                "wiki-de-1", "Far Monument", PlaceCategory.SIGHT,
                52.54, 13.40, 1200, false, PlaceSource.WIKIPEDIA, 1L, "de", "Far", null, null,
                null, null, null, null, null, null);
        Place near = new Place(
                "geoapify-2", "Near Cafe", PlaceCategory.CAFE,
                52.525, 13.370, 150, true, PlaceSource.GEOAPIFY, null, null, null, null, null,
                null, null, null, "coffee", null, null);
        when(wikipediaClient.fetchNearbyPlaces("de", 52.52498, 13.369114, 3000, 10))
                .thenReturn(List.of(far));
        when(placesClient.fetchPlaces(52.52498, 13.369114, 3000))
                .thenReturn(List.of(near));

        ContextEnrichmentResponse response = service.enrich(
                "Berlin Hbf", date, TravelMode.WALK_TRANSIT, "en", null, null,
                52.52498, 13.369114, "DE", "Europe/Berlin");

        verify(openMeteoClient, never()).geocode(any());
        assertThat(response.location().lat()).isEqualTo(52.52498);
        assertThat(response.location().lon()).isEqualTo(13.369114);
        assertThat(response.location().countryCode()).isEqualTo("DE");
        assertThat(response.places()).extracting(Place::name).containsExactly("Near Cafe", "Far Monument");
    }

    @Test
    void enrich_withPartialCoordinates_fallsBackToGeocode() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        when(openMeteoClient.geocode("Goslar")).thenReturn(Optional.of(GOSLAR));
        when(openMeteoClient.fetchForecast(51.90425, 10.42766, date, "Europe/Berlin"))
                .thenReturn(Optional.of(new WeatherSummary(
                        "Europe/Berlin", "Clear", 0, 5.0, false, null, List.of())));
        when(wikipediaClient.fetchNearbyPlaces("de", 51.90425, 10.42766, 3000, 10))
                .thenReturn(List.of());
        when(placesClient.fetchPlaces(51.90425, 10.42766, 3000)).thenReturn(List.of());

        ContextEnrichmentResponse response = service.enrich(
                "Goslar", date, TravelMode.WALK_TRANSIT, "en", null, null,
                52.52498, null, "DE", "Europe/Berlin");

        verify(openMeteoClient).geocode("Goslar");
        assertThat(response.location().lat()).isEqualTo(GOSLAR.lat());
    }
}
