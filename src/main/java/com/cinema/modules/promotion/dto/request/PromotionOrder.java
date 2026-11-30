package com.cinema.modules.promotion.dto.request;

import java.math.BigDecimal;
import java.time.Instant;

public record PromotionOrder(
        Long bookingId,
        Long userId,
        Long cinemaId,
        Instant showtimeStart,
        int ticketCount,
        BigDecimal ticketAmount,
        BigDecimal fnbAmount) {
}
