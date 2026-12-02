package com.cinema.modules.promotion.service.interfaces;

import com.cinema.modules.promotion.dto.response.PointsQuoteResponse;
import java.math.BigDecimal;

public interface ILoyaltyService {

    int earnPointsForBooking(Long userId, Long bookingId, BigDecimal paidAmount);

    int revokePointsForBooking(Long userId, Long bookingId);

    PointsQuoteResponse quoteRedemption(Long userId, BigDecimal payableAmount, int requestedPoints);

    void redeemForBooking(Long userId, Long bookingId, int points);

    void returnRedeemedPoints(Long bookingId);
}
