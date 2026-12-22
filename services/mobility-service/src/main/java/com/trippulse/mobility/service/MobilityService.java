package com.trippulse.mobility.service;

import com.trippulse.mobility.client.TransitousClient;
import com.trippulse.mobility.client.TransitousDtos.TransitousArea;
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
import com.trippulse.mobility.dto.TransitFilter;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class MobilityService {

    private static final Logger log = LoggerFactory.getLogger(MobilityService.class);
    private static final String SERVICE_NAME = "mobility-service";
    private static final String DEFAULT_TIMEZONE = "Europe/Berlin";
    private static final String BIKE_ADVISORY =
            "Check operator bike-ticket rules when bringing a bicycle on regional rail.";

    private final TransitousClient transitousClient;

    public MobilityService(TransitousClient transitousClient) {
        this.transitousClient = transitousClient;
    }

    @Cacheable(value = "stations", key = "#query.trim().toLowerCase() + ':' + #limit")
    public StationSearchResponse searchStations(String query, int limit) {
        List<TransitousStop> rawStops = transitousClient.geocode(query.trim());
        Set<String> seen = new HashSet<>();
        List<Station> stations = new ArrayList<>();
        for (TransitousStop stop : rawStops) {
            if (!isSupportedPlaceType(stop.type())) {
                continue;
            }
            Station station = toStation(stop);
            String dedupeKey = (nullToEmpty(station.name()) + "|" + nullToEmpty(station.area()) + "|" + nullToEmpty(station.placeType()))
                    .toLowerCase(Locale.ROOT);
            if (seen.add(dedupeKey)) {
                stations.add(station);
                if (stations.size() >= limit) {
                    break;
                }
            }
        }
        return new StationSearchResponse(query.trim(), stations, ServiceStatus.COMPLETE, List.of());
    }

    public JourneyResponse planJourneys(
            String origin,
            String destination,
            LocalDate date,
            LocalTime departureTime,
            LocalTime returnTime,
            TravelMode travelMode
    ) {
        return planJourneys(origin, destination, date, departureTime, returnTime, travelMode,
                TransitFilter.REGIONAL_ONLY, null, null, null, null);
    }

    @Cacheable(
            value = "journeys",
            key = "#origin + '|' + #destination + '|' + #date + '|' + #departureTime + '|' + #returnTime + '|' + #travelMode + '|' + #transitFilter + '|' + #originLat + '|' + #originLon + '|' + #destinationLat + '|' + #destinationLon"
    )
    public JourneyResponse planJourneys(
            String origin,
            String destination,
            LocalDate date,
            LocalTime departureTime,
            LocalTime returnTime,
            TravelMode travelMode,
            TransitFilter transitFilter,
            Double originLat,
            Double originLon,
            Double destinationLat,
            Double destinationLon
    ) {
        TravelMode effectiveMode = travelMode == null ? TravelMode.WALK_TRANSIT : travelMode;
        TransitFilter effectiveFilter = transitFilter == null ? TransitFilter.REGIONAL_ONLY : transitFilter;
        Station originStation = resolvePlace(origin, originLat, originLon);
        Station destinationStation = resolvePlace(destination, destinationLat, destinationLon);

        ZoneId originZone = safeZoneId(originStation.timezone());
        ZoneId destinationZone = safeZoneId(destinationStation.timezone());

        String fromPlace = toRoutingPlaceParam(originStation, originLat, originLon);
        String toPlace = toRoutingPlaceParam(destinationStation, destinationLat, destinationLon);

        String outboundUtc = toUtcIso(date, departureTime, originZone);
        TransitousPlanResponse outboundPlan = transitousClient.plan(
                fromPlace, toPlace, outboundUtc, effectiveMode, effectiveFilter);

        List<ServiceWarning> warnings = new ArrayList<>();
        List<String> advisories = new ArrayList<>();
        if (effectiveMode == TravelMode.BIKE_TRANSIT) {
            advisories.add(BIKE_ADVISORY);
        }

        Journey outbound = null;
        if (outboundPlan == null || outboundPlan.itineraries() == null || outboundPlan.itineraries().isEmpty()) {
            String message = "No outbound transit itineraries found for the requested route and time.";
            if (effectiveFilter == TransitFilter.REGIONAL_ONLY) {
                message += " Try switching to All trains (incl. ICE).";
            }
            warnings.add(new ServiceWarning(
                    SERVICE_NAME,
                    "MOBILITY_NO_ITINERARIES",
                    message,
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
                        toPlace, fromPlace, returnUtc, effectiveMode, effectiveFilter);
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
                        toPlace, fromPlace, ex.getMessage());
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
                effectiveFilter,
                outbound,
                returnJourney,
                advisories,
                status,
                warnings
        );
    }

    private Station resolvePlace(String query, Double explicitLat, Double explicitLon) {
        String trimmed = query.trim();
        boolean hasCoords = explicitLat != null && explicitLon != null;
        List<TransitousStop> stops = null;
        if (hasCoords) {
            try {
                stops = transitousClient.geocode(trimmed);
            } catch (RuntimeException ex) {
                log.warn("Geocode enrichment failed for explicit-coord place '{}': {}", trimmed, ex.getMessage());
            }
        } else {
            stops = transitousClient.geocode(trimmed);
        }

        if (stops != null && !stops.isEmpty()) {
            List<TransitousStop> candidateStops = stops;
            TransitousStop match = candidateStops.stream()
                    .filter(s -> trimmed.equals(s.id()))
                    .findFirst()
                    .or(() -> candidateStops.stream().filter(s -> isSupportedPlaceType(s.type())).findFirst())
                    .orElse(candidateStops.get(0));
            Station mapped = toStation(match);
            if (hasCoords) {
                return new Station(
                        mapped.id(),
                        trimmed,
                        explicitLat,
                        explicitLon,
                        mapped.countryCode(),
                        mapped.timezone(),
                        mapped.modes(),
                        mapped.placeType(),
                        mapped.area()
                );
            }
            return mapped;
        }

        if (hasCoords) {
            String coordId = formatCoord(explicitLat, explicitLon);
            return new Station(coordId, trimmed, explicitLat, explicitLon, null, DEFAULT_TIMEZONE, List.of(), "PLACE", null);
        }
        throw new StationNotFoundException("Station not found: " + trimmed);
    }

    private String toRoutingPlaceParam(Station station, Double explicitLat, Double explicitLon) {
        if (explicitLat != null && explicitLon != null) {
            return formatCoord(explicitLat, explicitLon);
        }
        String id = station.id();
        if ("STOP".equalsIgnoreCase(station.placeType())
                && id != null && !id.isBlank()
                && !id.startsWith("node/") && !id.startsWith("way/") && !id.startsWith("relation/")) {
            return id;
        }
        return formatCoord(station.lat(), station.lon());
    }

    private boolean isSupportedPlaceType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return true;
        }
        String upper = rawType.trim().toUpperCase(Locale.ROOT);
        return "STOP".equals(upper) || "PLACE".equals(upper) || "ADDRESS".equals(upper);
    }

    private String extractBestArea(TransitousStop stop) {
        if (stop.areas() == null || stop.areas().isEmpty()) {
            return null;
        }
        String stopName = stop.name() == null ? "" : stop.name().trim();
        return stop.areas().stream()
                .filter(a -> a != null && a.name() != null && !a.name().isBlank() && !a.name().trim().equalsIgnoreCase(stopName))
                .sorted((a, b) -> {
                    int matchedCmp = Boolean.compare(Boolean.TRUE.equals(b.matched()), Boolean.TRUE.equals(a.matched()));
                    if (matchedCmp != 0) {
                        return matchedCmp;
                    }
                    return Integer.compare(areaLevelRank(a.adminLevel()), areaLevelRank(b.adminLevel()));
                })
                .map(TransitousArea::name)
                .findFirst()
                .orElse(null);
    }

    private int areaLevelRank(Integer adminLevel) {
        if (adminLevel == null) {
            return 99;
        }
        return switch (adminLevel) {
            case 6 -> 1;
            case 8 -> 2;
            case 4 -> 3;
            default -> 10 + adminLevel;
        };
    }

    private String formatCoord(double lat, double lon) {
        return String.format(Locale.ROOT, "%.6f,%.6f", lat, lon);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private Station toStation(TransitousStop stop) {
        String timezone = safeZoneId(stop.tz()).getId();
        List<String> modes = stop.modes() == null ? List.of() : stop.modes();
        String placeType = (stop.type() == null || stop.type().isBlank())
                ? "STOP"
                : stop.type().trim().toUpperCase(Locale.ROOT);
        String id = (stop.id() == null || stop.id().isBlank())
                ? "addr:" + formatCoord(stop.lat(), stop.lon())
                : stop.id();
        return new Station(id, stop.name(), stop.lat(), stop.lon(), stop.country(), timezone, modes,
                placeType, extractBestArea(stop));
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
            case "REGIONAL_FAST_RAIL", "REGIONAL_RAIL", "RAIL" -> TransitLegMode.REGIONAL_RAIL;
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
