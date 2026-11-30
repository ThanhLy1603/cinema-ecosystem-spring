package com.cinema.modules.promotion.dto.response;

import java.math.BigDecimal;

public record AppliedPromotionResponse(String code, String title, BigDecimal discountAmount, String ineligibleReason) {
}
