package com.cinema.modules.booking.dto.response;

import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.cinema.enums.ScreenType;

import java.time.Instant;
import java.util.List;

public record SeatSuggestionResponse(
        Long showtimeId,
        Long movieId,
        String movieSlug,
        String movieTitle,
        String cinemaName,
        String hallName,
        ScreenType screenType,
        Instant startTime,
        int quantity,
        String seatTypeCode,
        SeatZonePreference preference,
        int availableSeatCount,
        List<String> hallSeatTypeCodes,
        List<SeatSuggestionOptionResponse> options) {
}
