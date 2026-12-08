package com.cinema.modules.ai.dto.response;

import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.cinema.enums.ScreenType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record AiTicketSummaryResponse(
        String bookingCode,
        BookingStatus status,
        Long showtimeId,
        String movieSlug,
        String movieTitle,
        String posterUrl,
        String cinemaName,
        String hallName,
        ScreenType screenType,
        Instant startTime,
        List<String> seatLabels,
        boolean hasFnb,
        BigDecimal finalAmount,
        int ticketCount,
        int checkedInCount,
        Instant expiresAt) {
}
