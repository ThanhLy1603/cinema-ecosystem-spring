package com.cinema.modules.promotion.dto.response;

public record PromotionQuoteResponse(AppliedPromotionResponse appliedPromotion, String codeError, boolean codeFound) {
}
