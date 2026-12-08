package com.cinema.modules.booking.dto.response;

import com.cinema.modules.cinema.enums.ScreenType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SeatHoldProposalResponse(
        Long showtimeId,
        Long movieId,
        String movieSlug,
        String movieTitle,
        String posterUrl,
        String cinemaName,
        String hallName,
        ScreenType screenType,
        Instant startTime,
        List<SuggestedSeatResponse> seats,
        BigDecimal totalPrice) {
}
