package com.cinema.modules.promotion.model;

import com.cinema.modules.promotion.enums.PromotionRejection;

import java.math.BigDecimal;

public record PromotionEvaluation(PromotionRejection rejection, String message, BigDecimal discountAmount) {

    public boolean eligible() {
        return rejection == null;
    }
}
