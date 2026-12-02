package com.cinema.modules.promotion.service.interfaces;

import com.cinema.modules.promotion.dto.request.PromotionOrder;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.dto.response.PromotionQuoteResponse;

import java.util.List;
import java.util.Optional;

public interface IPromotionUsageService {

    boolean hasActiveUsage(Long bookingId);

    PromotionQuoteResponse quote(PromotionOrder promotionOrder, String enteredCode);

    Optional<AppliedPromotionResponse> reserveBest(PromotionOrder promotionOrder, String enteredCode);

    Optional<AppliedPromotionResponse> findReserved(Long bookingId);

    Optional<AppliedPromotionResponse> reevaluate(PromotionOrder promotionOrder);

    Optional<AppliedPromotionResponse> findApplied(PromotionOrder promotionOrder);

    void release(Long bookingId);

    void releaseExpiredBookings(List<Long> bookingIds);

    void confirm(Long bookingId);
}
