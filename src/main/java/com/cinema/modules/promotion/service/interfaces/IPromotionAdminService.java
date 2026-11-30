package com.cinema.modules.promotion.service.interfaces;

import com.cinema.modules.promotion.dto.request.PromotionRequest;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.enums.PromotionStatus;

import java.util.List;

public interface IPromotionAdminService {

    List<AdminPromotionResponse> listPromotions();

    void validateNewPromotion(PromotionRequest promotionRequest);

    void validatePromotionUpdate(Long promotionId, PromotionRequest promotionRequest);

    AdminPromotionResponse createPromotion(PromotionRequest promotionRequest);

    AdminPromotionResponse updatePromotion(Long promotionId, PromotionRequest promotionRequest);

    AdminPromotionResponse updateThumbnail(Long promotionId, String thumbnailUrl);

    AdminPromotionResponse changeStatus(Long promotionId, PromotionStatus promotionStatus);
}
