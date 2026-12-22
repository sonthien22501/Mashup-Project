package com.trippulse.mobility.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

public final class TransitousDtos {

    private TransitousDtos() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TransitousArea(
            String name,
            Integer adminLevel,
            Boolean matched
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TransitousStop(
            String type,
            String name,
            String id,
            double lat,
            double lon,
            String country,
            String tz,
            List<String> modes,
            List<TransitousArea> areas
    ) {
        public TransitousStop(
                String type,
                String name,
                String id,
                double lat,
                double lon,
                String country,
                String tz,
                List<String> modes
        ) {
            this(type, name, id, lat, lon, country, tz, modes, List.of());
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TransitousPlanResponse(
            List<TransitousItinerary> itineraries
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TransitousItinerary(
            long duration,
            String startTime,
            String endTime,
            int transfers,
            List<TransitousLeg> legs
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TransitousLeg(
            String mode,
            String startTime,
            String endTime,
            String routeShortName,
            String displayName,
            String agencyName,
            String headsign,
            boolean realTime,
            boolean cancelled,
            TransitousStopRef from,
            TransitousStopRef to
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TransitousStopRef(
            String name,
            String stopId
    ) {
    }
}
