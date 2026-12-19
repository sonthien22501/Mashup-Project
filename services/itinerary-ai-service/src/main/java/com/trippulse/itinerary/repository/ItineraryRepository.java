package com.trippulse.itinerary.repository;

import com.trippulse.itinerary.entity.ItineraryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ItineraryRepository extends JpaRepository<ItineraryEntity, UUID> {
}
