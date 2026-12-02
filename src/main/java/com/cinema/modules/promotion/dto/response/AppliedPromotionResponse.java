package com.cinema.modules.promotion.dto.response;

import com.cinema.modules.promotion.enums.PromotionApplicationMode;

import java.math.BigDecimal;

public record AppliedPromotionResponse(
        String code,
        String title,
        BigDecimal discountAmount,
        String ineligibleReason,
        PromotionApplicationMode applicationMode) {
}
