package com.cinema.modules.promotion.listener;

import com.cinema.modules.booking.event.BookingClosedEvent;
import com.cinema.modules.booking.event.BookingPaidEvent;
import com.cinema.modules.booking.event.BookingRefundedEvent;
import com.cinema.modules.booking.event.BookingsExpiredEvent;
import com.cinema.modules.promotion.service.interfaces.IPromotionUsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PromotionBookingListener {

    private final IPromotionUsageService promotionUsageService;

    @EventListener
    public void onBookingPaid(BookingPaidEvent bookingPaidEvent) {
        promotionUsageService.confirm(bookingPaidEvent.bookingId());
    }

    @EventListener
    public void onBookingRefunded(BookingRefundedEvent bookingRefundedEvent) {
        promotionUsageService.release(bookingRefundedEvent.bookingId());
    }

    @EventListener
    public void onBookingClosed(BookingClosedEvent bookingClosedEvent) {
        promotionUsageService.release(bookingClosedEvent.bookingId());
    }

    @EventListener
    public void onBookingsExpired(BookingsExpiredEvent bookingsExpiredEvent) {
        promotionUsageService.releaseExpiredBookings(bookingsExpiredEvent.bookingIds());
    }
}
