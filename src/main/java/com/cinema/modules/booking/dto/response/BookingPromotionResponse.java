package com.cinema.modules.booking.dto.response;

import com.cinema.modules.promotion.enums.PromotionApplicationMode;

import java.math.BigDecimal;

public record BookingPromotionResponse(
        String code,
        String title,
        PromotionApplicationMode applicationMode,
        String enteredCode,
        BigDecimal discountAmount,
        String ineligibleReason,
        BigDecimal totalAmount,
        BigDecimal finalAmount,
        boolean paymentLocked,
        int pointsBalance,
        int maxRedeemablePoints,
        int requestedPoints,
        int appliedPoints,
        BigDecimal pointsDiscountAmount) {
}
