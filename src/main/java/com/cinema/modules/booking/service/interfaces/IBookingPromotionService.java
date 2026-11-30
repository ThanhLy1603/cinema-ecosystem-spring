package com.cinema.modules.booking.service.interfaces;

import com.cinema.modules.booking.dto.response.BookingPromotionResponse;

public interface IBookingPromotionService {

    BookingPromotionResponse getAppliedPromotion(Long userId);

    BookingPromotionResponse applyPromotion(Long userId, String code);

    BookingPromotionResponse removePromotion(Long userId);
}
