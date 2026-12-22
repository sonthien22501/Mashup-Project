package com.trippulse.gateway.dto;

import java.time.LocalDate;
import java.util.List;

public record HolidayInfo(
        LocalDate date,
        String localName,
        String name,
        String countryCode,
        boolean global,
        List<String> counties,
        String advisory
) {
}
