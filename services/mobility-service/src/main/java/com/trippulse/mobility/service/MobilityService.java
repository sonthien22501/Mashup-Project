package com.trippulse.mobility.service;

import com.trippulse.mobility.client.TransitousClient;
import com.trippulse.mobility.client.TransitousDtos.TransitousItinerary;
import com.trippulse.mobility.client.TransitousDtos.TransitousLeg;
import com.trippulse.mobility.client.TransitousDtos.TransitousPlanResponse;
import com.trippulse.mobility.client.TransitousDtos.TransitousStop;
import com.trippulse.mobility.dto.Journey;
import com.trippulse.mobility.dto.JourneyResponse;
import com.trippulse.mobility.dto.ServiceStatus;
import com.trippulse.mobility.dto.ServiceWarning;
import com.trippulse.mobility.dto.Station;
import com.trippulse.mobility.dto.StationSearchResponse;
import com.trippulse.mobility.dto.TransitLeg;
import com.trippulse.mobility.dto.TransitLegMode;
import com.trippulse.mobility.dto.TravelMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class MobilityService {

    private static final Logger log = LoggerFactory.getLogger(MobilityService.class);
    private static final String SERVICE_NAME = "mobility-service";
    private static final String DEFAULT_TIMEZONE = "Europe/Berlin";
    private static final String BIKE_ADVISORY =
            "Check operator bike-ticket rules when combining BIKE_TRANSIT with regional rail.";

    private final TransitousClient transitousClient;

    public MobilityService(TransitousClient transitousClient) {
        this.transitousClient = transitousClient;
    }

    @Cacheable(value = "stations", key = "#query.trim().toLowerCase() + ':' + #limit")
    public StationSearchResponse searchStations(String query, int limit) {
        List<TransitousStop> rawStops = transitousClient.geocode(query.trim());
        List<Station> stations = rawStops.stream()
                .limit(limit)
                .map(this::toStation)
                .toList();
        return new StationSearchResponse(query.trim(), stations, ServiceStatus.COMPLETE, List.of());
    }

    @Cacheable(
            value = "journeys",
            key = "#origin + '|' + #destination + '|' + #date + '|' + #departureTime + '|' + #returnTime + '|' + #travelMode"
    )
    public JourneyResponse planJourneys(
            String origin,
            String destination,
            LocalDate date,
            LocalTime departureTime,
            LocalTime returnTime,
            TravelMode travelMode
    ) {
        TravelMode effectiveMode = travelMode == null ? TravelMode.WALK_TRANSIT : travelMode;
        Station originStation = resolveStation(origin);
        Station destinationStation = resolveStation(destination);

        ZoneId originZone = safeZoneId(originStation.timezone());
        ZoneId destinationZone = safeZoneId(destinationStation.timezone());

        String outboundUtc = toUtcIso(date, departureTime, originZone);
        TransitousPlanResponse outboundPlan = transitousClient.plan(
                originStation.id(), destinationStation.id(), outboundUtc, effectiveMode);

        List<ServiceWarning> warnings = new ArrayList<>();
        List<String> advisories = new ArrayList<>();
        if (effectiveMode == TravelMode.BIKE_TRANSIT) {
            advisories.add(BIKE_ADVISORY);
        }

        Journey outbound = null;
        if (outboundPlan == null || outboundPlan.itineraries() == null || outboundPlan.itineraries().isEmpty()) {
            warnings.add(new ServiceWarning(
                    SERVICE_NAME,
                    "MOBILITY_NO_ITINERARIES",
                    "No outbound transit itineraries found for the requested route and time.",
                    false
            ));
        } else {
            outbound = toJourney(outboundPlan.itineraries().get(0), destinationZone);
        }

        Journey returnJourney = null;
        if (returnTime != null) {
            String returnUtc = toUtcIso(date, returnTime, destinationZone);
            try {
                TransitousPlanResponse returnPlan = transitousClient.plan(
                        destinationStation.id(), originStation.id(), returnUtc, effectiveMode);
                if (returnPlan == null || returnPlan.itineraries() == null || returnPlan.itineraries().isEmpty()) {
                    warnings.add(new ServiceWarning(
                            SERVICE_NAME,
                            "MOBILITY_RETURN_UNAVAILABLE",
                            "No return transit itineraries found for the requested return time.",
                            false
                    ));
                } else {
                    returnJourney = toJourney(returnPlan.itineraries().get(0), destinationZone);
                }
            } catch (RuntimeException ex) {
                log.warn("Return journey lookup failed for {} -> {}: {}",
                        destinationStation.id(), originStation.id(), ex.getMessage());
                warnings.add(new ServiceWarning(
                        SERVICE_NAME,
                        "MOBILITY_RETURN_UNAVAILABLE",
                        "Return transit lookup failed; returning outbound result only.",
                        true
                ));
            }
        }

        ServiceStatus status = warnings.isEmpty() ? ServiceStatus.COMPLETE : ServiceStatus.PARTIAL;
        return new JourneyResponse(
                originStation,
                destinationStation,
                destinationZone.getId(),
                effectiveMode,
                outbound,
                returnJourney,
                advisories,
                status,
                warnings
        );
    }

    private Station resolveStation(String query) {
        String trimmed = query.trim();
        List<TransitousStop> stops = transitousClient.geocode(trimmed);
        if (stops == null || stops.isEmpty()) {
            throw new StationNotFoundException("Station not found: " + trimmed);
        }
        TransitousStop match = stops.stream()
                .filter(s -> trimmed.equals(s.id()))
                .findFirst()
                .orElse(stops.get(0));
        return toStation(match);
    }

    private Station toStation(TransitousStop stop) {
        String timezone = safeZoneId(stop.tz()).getId();
        List<String> modes = stop.modes() == null ? List.of() : stop.modes();
        return new Station(stop.id(), stop.name(), stop.lat(), stop.lon(), stop.country(), timezone, modes);
    }

    private Journey toJourney(TransitousItinerary itinerary, ZoneId targetZone) {
        List<TransitLeg> legs = itinerary.legs() == null ? List.of() : itinerary.legs().stream()
                .map(leg -> toTransitLeg(leg, targetZone))
                .toList();
        int durationMinutes = (int) Math.max(0, Math.round(itinerary.duration() / 60.0));
        return new Journey(
                toOffsetDateTime(itinerary.startTime(), targetZone),
                toOffsetDateTime(itinerary.endTime(), targetZone),
                durationMinutes,
                Math.max(0, itinerary.transfers()),
                legs
        );
    }

    private TransitLeg toTransitLeg(TransitousLeg leg, ZoneId targetZone) {
        String lineName = leg.displayName() != null && !leg.displayName().isBlank()
                ? leg.displayName()
                : leg.routeShortName();
        String fromName = leg.from() != null && leg.from().name() != null ? leg.from().name() : "";
        String toName = leg.to() != null && leg.to().name() != null ? leg.to().name() : "";
        return new TransitLeg(
                mapLegMode(leg.mode()),
                lineName,
                leg.agencyName(),
                leg.headsign(),
                fromName,
                toName,
                toOffsetDateTime(leg.startTime(), targetZone),
                toOffsetDateTime(leg.endTime(), targetZone),
                null,
                leg.cancelled()
        );
    }

    private TransitLegMode mapLegMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return TransitLegMode.OTHER;
        }
        return switch (mode.trim().toUpperCase(Locale.ROOT)) {
            case "BIKE" -> TransitLegMode.BIKE;
            case "WALK" -> TransitLegMode.WALK;
            case "CAR" -> TransitLegMode.CAR;
            case "REGIONAL_RAIL", "RAIL" -> TransitLegMode.REGIONAL_RAIL;
            case "HIGHSPEED_RAIL" -> TransitLegMode.HIGHSPEED_RAIL;
            case "SUBURBAN" -> TransitLegMode.SUBURBAN;
            case "BUS", "COACH" -> TransitLegMode.BUS;
            case "TRAM" -> TransitLegMode.TRAM;
            case "SUBWAY", "METRO" -> TransitLegMode.SUBWAY;
            case "FERRY" -> TransitLegMode.FERRY;
            default -> TransitLegMode.OTHER;
        };
    }

    private String toUtcIso(LocalDate date, LocalTime time, ZoneId zone) {
        return ZonedDateTime.of(date, time, zone).toInstant().toString();
    }

    private OffsetDateTime toOffsetDateTime(String isoUtc, ZoneId targetZone) {
        return Instant.parse(isoUtc).atZone(targetZone).toOffsetDateTime();
    }

    private ZoneId safeZoneId(String rawTimezone) {
        if (rawTimezone == null || rawTimezone.isBlank()) {
            return ZoneId.of(DEFAULT_TIMEZONE);
        }
        try {
            return ZoneId.of(rawTimezone.trim());
        } catch (RuntimeException ex) {
            return ZoneId.of(DEFAULT_TIMEZONE);
        }
    }
}
