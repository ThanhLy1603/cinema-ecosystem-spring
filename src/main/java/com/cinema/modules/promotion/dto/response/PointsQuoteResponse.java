package com.cinema.modules.promotion.dto.response;

import java.math.BigDecimal;

public record PointsQuoteResponse(int balance, int maxPoints, int appliedPoints, BigDecimal discountAmount) {
}
