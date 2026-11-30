package com.cinema.modules.promotion.service.interfaces;

import com.cinema.modules.promotion.dto.request.PromotionOrder;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;

import java.util.Optional;

public interface IPromotionUsageService {

    boolean hasActiveUsage(Long bookingId);

    AppliedPromotionResponse reserve(PromotionOrder promotionOrder, String code);

    Optional<AppliedPromotionResponse> reevaluate(PromotionOrder promotionOrder);

    Optional<AppliedPromotionResponse> findApplied(PromotionOrder promotionOrder);

    void release(Long bookingId);

    void confirm(Long bookingId);
}
