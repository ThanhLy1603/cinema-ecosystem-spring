package com.cinema.modules.promotion.listener;

import com.cinema.modules.booking.event.BookingPaidEvent;
import com.cinema.modules.booking.event.BookingRefundedEvent;
import com.cinema.modules.promotion.service.interfaces.IMembershipTierService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MembershipTierBookingListener {

    private final IMembershipTierService membershipTierService;

    @EventListener
    public void onBookingPaid(BookingPaidEvent bookingPaidEvent) {
        refreshTier(bookingPaidEvent.userId());
    }

    @EventListener
    public void onBookingRefunded(BookingRefundedEvent bookingRefundedEvent) {
        refreshTier(bookingRefundedEvent.userId());
    }

    private void refreshTier(Long userId) {
        if (userId != null) {
            membershipTierService.refreshTier(userId);
        }
    }
}
