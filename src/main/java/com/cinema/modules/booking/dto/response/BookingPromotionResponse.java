package com.cinema.modules.booking.dto.response;

import java.math.BigDecimal;

public record BookingPromotionResponse(
        String code,
        String title,
        BigDecimal discountAmount,
        String ineligibleReason,
        BigDecimal totalAmount,
        BigDecimal finalAmount) {
}
