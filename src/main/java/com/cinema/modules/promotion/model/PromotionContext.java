package com.cinema.modules.promotion.model;

import com.cinema.modules.auth.enums.MembershipTier;

import java.math.BigDecimal;
import java.time.Instant;

public record PromotionContext(
        MembershipTier membershipTier,
        Long cinemaId,
        Instant showtimeStart,
        int ticketCount,
        BigDecimal ticketAmount,
        BigDecimal fnbAmount,
        int userUsageCount,
        boolean holdsReservation,
        Instant now) {
}
