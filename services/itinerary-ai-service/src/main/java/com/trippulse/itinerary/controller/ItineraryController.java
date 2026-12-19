package com.trippulse.itinerary.controller;

import com.trippulse.itinerary.dto.ComposeItineraryRequest;
import com.trippulse.itinerary.dto.ItineraryResponse;
import com.trippulse.itinerary.dto.SpotStoryRequest;
import com.trippulse.itinerary.dto.SpotStoryResponse;
import com.trippulse.itinerary.service.ItineraryComposerService;
import com.trippulse.itinerary.service.SpotStoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/itineraries")
public class ItineraryController {

    private final ItineraryComposerService itineraryComposerService;
    private final SpotStoryService spotStoryService;

    public ItineraryController(
            ItineraryComposerService itineraryComposerService,
            SpotStoryService spotStoryService
    ) {
        this.itineraryComposerService = itineraryComposerService;
        this.spotStoryService = spotStoryService;
    }

    @PostMapping("/compose")
    @ResponseStatus(HttpStatus.CREATED)
    public ItineraryResponse composeItinerary(@Valid @RequestBody ComposeItineraryRequest request) {
        return itineraryComposerService.compose(request);
    }

    @GetMapping("/{tripId}")
    public ItineraryResponse getItineraryById(@PathVariable UUID tripId) {
        return itineraryComposerService.getByTripId(tripId);
    }

    @PostMapping("/spot-story")
    public SpotStoryResponse generateSpotStory(@Valid @RequestBody SpotStoryRequest request) {
        return spotStoryService.generateStory(request);
    }
}
