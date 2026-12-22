package com.trippulse.itinerary.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "itineraries")
public class ItineraryEntity {

    @Id
    @Column(name = "trip_id", nullable = false)
    private UUID tripId;

    @Column(name = "short_code", nullable = false, unique = true, length = 16)
    private String shortCode;

    @Column(name = "origin", nullable = false, length = 255)
    private String origin;

    @Column(name = "destination", nullable = false, length = 255)
    private String destination;

    @Column(name = "trip_date", nullable = false)
    private LocalDate tripDate;

    @Column(name = "destination_timezone", nullable = false, length = 64)
    private String destinationTimezone;

    @Column(name = "country_code", nullable = false, length = 8)
    private String countryCode;

    @Column(name = "travel_mode", nullable = false, length = 32)
    private String travelMode;

    @Column(name = "target_lang", nullable = false, length = 8)
    private String targetLang;

    @Column(name = "budget_eur", nullable = false)
    private double budgetEur;

    @Column(name = "total_estimated_cost_eur", nullable = false)
    private double totalEstimatedCostEur;

    @Column(name = "generation_mode", nullable = false, length = 32)
    private String generationMode;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "weather_advisory", columnDefinition = "TEXT")
    private String weatherAdvisory;

    @Column(name = "bike_advisory", columnDefinition = "TEXT")
    private String bikeAdvisory;

    @Column(name = "transit_json", columnDefinition = "TEXT")
    private String transitJson;

    @Column(name = "weather_json", columnDefinition = "TEXT")
    private String weatherJson;

    @Column(name = "holiday_json", columnDefinition = "TEXT")
    private String holidayJson;

    @Column(name = "places_json", nullable = false, columnDefinition = "TEXT")
    private String placesJson;

    @Column(name = "items_json", nullable = false, columnDefinition = "TEXT")
    private String itemsJson;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "warnings_json", nullable = false, columnDefinition = "TEXT")
    private String warningsJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public UUID getTripId() {
        return tripId;
    }

    public void setTripId(UUID tripId) {
        this.tripId = tripId;
    }

    public String getShortCode() {
        return shortCode;
    }

    public void setShortCode(String shortCode) {
        this.shortCode = shortCode;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public LocalDate getTripDate() {
        return tripDate;
    }

    public void setTripDate(LocalDate tripDate) {
        this.tripDate = tripDate;
    }

    public String getDestinationTimezone() {
        return destinationTimezone;
    }

    public void setDestinationTimezone(String destinationTimezone) {
        this.destinationTimezone = destinationTimezone;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public void setCountryCode(String countryCode) {
        this.countryCode = countryCode;
    }

    public String getTravelMode() {
        return travelMode;
    }

    public void setTravelMode(String travelMode) {
        this.travelMode = travelMode;
    }

    public String getTargetLang() {
        return targetLang;
    }

    public void setTargetLang(String targetLang) {
        this.targetLang = targetLang;
    }

    public double getBudgetEur() {
        return budgetEur;
    }

    public void setBudgetEur(double budgetEur) {
        this.budgetEur = budgetEur;
    }

    public double getTotalEstimatedCostEur() {
        return totalEstimatedCostEur;
    }

    public void setTotalEstimatedCostEur(double totalEstimatedCostEur) {
        this.totalEstimatedCostEur = totalEstimatedCostEur;
    }

    public String getGenerationMode() {
        return generationMode;
    }

    public void setGenerationMode(String generationMode) {
        this.generationMode = generationMode;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getWeatherAdvisory() {
        return weatherAdvisory;
    }

    public void setWeatherAdvisory(String weatherAdvisory) {
        this.weatherAdvisory = weatherAdvisory;
    }

    public String getBikeAdvisory() {
        return bikeAdvisory;
    }

    public void setBikeAdvisory(String bikeAdvisory) {
        this.bikeAdvisory = bikeAdvisory;
    }

    public String getTransitJson() {
        return transitJson;
    }

    public void setTransitJson(String transitJson) {
        this.transitJson = transitJson;
    }

    public String getWeatherJson() {
        return weatherJson;
    }

    public void setWeatherJson(String weatherJson) {
        this.weatherJson = weatherJson;
    }

    public String getHolidayJson() {
        return holidayJson;
    }

    public void setHolidayJson(String holidayJson) {
        this.holidayJson = holidayJson;
    }

    public String getPlacesJson() {
        return placesJson;
    }

    public void setPlacesJson(String placesJson) {
        this.placesJson = placesJson;
    }

    public String getItemsJson() {
        return itemsJson;
    }

    public void setItemsJson(String itemsJson) {
        this.itemsJson = itemsJson;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getWarningsJson() {
        return warningsJson;
    }

    public void setWarningsJson(String warningsJson) {
        this.warningsJson = warningsJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
