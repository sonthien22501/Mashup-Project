package com.trippulse.itinerary.service;

import java.util.UUID;

public class ItineraryNotFoundException extends RuntimeException {

    public ItineraryNotFoundException(UUID tripId) {
        super("No persisted itinerary found for tripId: " + tripId);
    }

    public ItineraryNotFoundException(String shortCode) {
        super("No persisted itinerary found for shortCode: " + shortCode);
    }
}
