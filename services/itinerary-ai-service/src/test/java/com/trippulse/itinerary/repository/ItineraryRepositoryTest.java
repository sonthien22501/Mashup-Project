package com.trippulse.itinerary.repository;

import com.trippulse.itinerary.entity.ItineraryEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ItineraryRepositoryTest {

    @Autowired
    private ItineraryRepository itineraryRepository;

    @Test
    void saveAndFindById_persistsAllItineraryFieldsThroughFlywaySchema() {
        UUID tripId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-10T08:00:00Z");

        ItineraryEntity entity = new ItineraryEntity();
        entity.setTripId(tripId);
        entity.setShortCode("TP-7K4M2X");
        entity.setOrigin("Hildesheim");
        entity.setDestination("Goslar");
        entity.setTripDate(LocalDate.of(2026, 12, 10));
        entity.setDestinationTimezone("Europe/Berlin");
        entity.setCountryCode("DE");
        entity.setTravelMode("BIKE_TRANSIT");
        entity.setTargetLang("en");
        entity.setBudgetEur(45.0);
        entity.setTotalEstimatedCostEur(24.5);
        entity.setGenerationMode("DETERMINISTIC_FALLBACK");
        entity.setSummary("Rain-resilient historic day trip in Goslar.");
        entity.setWeatherAdvisory("High rain probability (75%); indoor stops prioritized.");
        entity.setBikeAdvisory("Wet road conditions expected; check regional rail bike carriage rules.");
        entity.setTransitJson("{\"advisories\":[\"Bring bike ticket\"]}");
        entity.setWeatherJson("{\"timezone\":\"Europe/Berlin\",\"maxRainProbability\":75,\"indoorRecommended\":true}");
        entity.setHolidayJson("{\"date\":\"2026-12-25\",\"name\":\"Christmas Day\"}");
        entity.setPlacesJson("[{\"id\":\"wiki-de-3031865\",\"name\":\"Großes Heiliges Kreuz\"}]");
        entity.setItemsJson("[{\"placeId\":\"wiki-de-3031865\",\"title\":\"Großes Heiliges Kreuz\"}]");
        entity.setStatus("PARTIAL");
        entity.setWarningsJson("[{\"service\":\"itinerary-ai-service\",\"code\":\"LLM_FALLBACK_USED\",\"message\":\"fallback\",\"fallbackUsed\":true}]");
        entity.setCreatedAt(createdAt);

        itineraryRepository.saveAndFlush(entity);

        Optional<ItineraryEntity> reloaded = itineraryRepository.findById(tripId);
        assertThat(reloaded).isPresent();
        ItineraryEntity found = reloaded.get();
        assertThat(found.getTripId()).isEqualTo(tripId);
        assertThat(found.getShortCode()).isEqualTo("TP-7K4M2X");
        assertThat(found.getDestinationTimezone()).isEqualTo("Europe/Berlin");
        assertThat(found.getTravelMode()).isEqualTo("BIKE_TRANSIT");
        assertThat(found.getTransitJson()).contains("Bring bike ticket");
        assertThat(found.getWeatherJson()).contains("75");
        assertThat(found.getHolidayJson()).contains("Christmas Day");
        assertThat(found.getPlacesJson()).contains("wiki-de-3031865");
        assertThat(found.getItemsJson()).contains("Großes Heiliges Kreuz");
        assertThat(found.getWarningsJson()).contains("LLM_FALLBACK_USED");
        assertThat(found.getCreatedAt()).isEqualTo(createdAt);

        Optional<ItineraryEntity> byShortCode = itineraryRepository.findByShortCode("TP-7K4M2X");
        assertThat(byShortCode).isPresent();
        assertThat(byShortCode.get().getTripId()).isEqualTo(tripId);
        assertThat(itineraryRepository.existsByShortCode("TP-7K4M2X")).isTrue();

        ItineraryEntity duplicate = new ItineraryEntity();
        duplicate.setTripId(UUID.randomUUID());
        duplicate.setShortCode("TP-7K4M2X");
        duplicate.setOrigin("Hildesheim");
        duplicate.setDestination("Goslar");
        duplicate.setTripDate(LocalDate.of(2026, 12, 10));
        duplicate.setDestinationTimezone("Europe/Berlin");
        duplicate.setCountryCode("DE");
        duplicate.setTravelMode("WALK_TRANSIT");
        duplicate.setTargetLang("en");
        duplicate.setBudgetEur(30.0);
        duplicate.setTotalEstimatedCostEur(10.0);
        duplicate.setGenerationMode("LLM");
        duplicate.setPlacesJson("[]");
        duplicate.setItemsJson("[]");
        duplicate.setStatus("COMPLETE");
        duplicate.setWarningsJson("[]");
        duplicate.setCreatedAt(createdAt);

        assertThatThrownBy(() -> itineraryRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
