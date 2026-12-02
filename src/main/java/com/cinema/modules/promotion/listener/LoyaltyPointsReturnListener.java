package com.cinema.modules.promotion.listener;

import com.cinema.modules.booking.event.BookingClosedEvent;
import com.cinema.modules.booking.event.BookingsExpiredEvent;
import com.cinema.modules.promotion.service.interfaces.ILoyaltyService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LoyaltyPointsReturnListener {

    private final ILoyaltyService loyaltyService;

    @EventListener
    public void onBookingClosed(BookingClosedEvent bookingClosedEvent) {
        loyaltyService.returnRedeemedPoints(bookingClosedEvent.bookingId());
    }

    @EventListener
    public void onBookingsExpired(BookingsExpiredEvent bookingsExpiredEvent) {
        bookingsExpiredEvent.bookingIds().forEach(loyaltyService::returnRedeemedPoints);
    }
}
