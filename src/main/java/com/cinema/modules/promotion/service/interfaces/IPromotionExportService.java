package com.cinema.modules.promotion.service.interfaces;

import com.cinema.modules.promotion.enums.PromotionState;

public interface IPromotionExportService {

    byte[] exportPromotions(Long actorUserId, String keyword, PromotionState promotionState);
}
