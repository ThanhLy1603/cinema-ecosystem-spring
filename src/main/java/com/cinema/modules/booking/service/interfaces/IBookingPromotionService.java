package com.cinema.modules.booking.service.interfaces;

import com.cinema.modules.booking.dto.response.BookingPromotionResponse;

public interface IBookingPromotionService {

    BookingPromotionResponse getAppliedPromotion(Long userId, Long bookingId);

    BookingPromotionResponse applyPromotion(Long userId, Long bookingId, String code);

    BookingPromotionResponse removePromotion(Long userId, Long bookingId);

    BookingPromotionResponse applyPoints(Long userId, Long bookingId, int points);

    BookingPromotionResponse removePoints(Long userId, Long bookingId);
}
