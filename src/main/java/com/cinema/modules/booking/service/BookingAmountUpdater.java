package com.cinema.modules.booking.service;

import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.repository.BookingFnbDetailRepository;
import com.cinema.modules.booking.repository.SeatReservationRepository;
import com.cinema.modules.promotion.dto.request.PromotionOrder;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.service.interfaces.IPromotionUsageService;
import com.cinema.modules.showtime.service.interfaces.IShowtimeQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class BookingAmountUpdater {

    private final BookingFnbDetailRepository bookingFnbDetailRepository;
    private final SeatReservationRepository seatReservationRepository;
    private final IShowtimeQueryService showtimeQueryService;
    private final IPromotionUsageService promotionUsageService;

    public void update(Booking booking, BigDecimal ticketAmount, BigDecimal fnbAmount) {
        BigDecimal discountAmount = promotionUsageService.hasActiveUsage(booking.getId())
                ? promotionUsageService.reevaluate(toPromotionOrder(booking, ticketAmount, fnbAmount))
                        .map(AppliedPromotionResponse::discountAmount)
                        .orElse(BigDecimal.ZERO)
                : BigDecimal.ZERO;
        applyAmounts(booking, ticketAmount.add(fnbAmount), discountAmount);
    }

    public void applyAmounts(Booking booking, BigDecimal totalAmount, BigDecimal discountAmount) {
        booking.setTotalAmount(totalAmount);
        booking.setDiscountAmount(discountAmount);
        booking.setFinalAmount(totalAmount.subtract(discountAmount));
    }

    public PromotionOrder toPromotionOrder(Booking booking) {
        BigDecimal fnbAmount = Objects.requireNonNullElse(
                bookingFnbDetailRepository.sumAmountByBookingId(booking.getId()), BigDecimal.ZERO);
        BigDecimal totalAmount = Objects.requireNonNullElse(booking.getTotalAmount(), BigDecimal.ZERO);
        return toPromotionOrder(booking, totalAmount.subtract(fnbAmount), fnbAmount);
    }

    private PromotionOrder toPromotionOrder(Booking booking, BigDecimal ticketAmount, BigDecimal fnbAmount) {
        return new PromotionOrder(
                booking.getId(),
                booking.getUserId(),
                booking.getCinemaId(),
                showtimeQueryService.findShowtimeInfo(booking.getShowtimeId()).orElseThrow().startTime(),
                seatReservationRepository.findByBookingIdOrderBySeatId(booking.getId()).size(),
                ticketAmount,
                fnbAmount);
    }
}
