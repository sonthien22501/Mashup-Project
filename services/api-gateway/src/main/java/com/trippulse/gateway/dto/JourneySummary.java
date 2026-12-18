package com.trippulse.gateway.dto;

import java.util.List;

public record JourneySummary(
        Station originStation,
        Station destinationStation,
        Journey outbound,
        Journey returnJourney,
        List<String> advisories
) {
}
