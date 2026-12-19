package com.trippulse.mobility.dto;

import java.util.List;

public record StationSearchResponse(
        String query,
        List<Station> stations,
        ServiceStatus status,
        List<ServiceWarning> warnings
) {
}
