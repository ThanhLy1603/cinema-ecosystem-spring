package com.cinema.modules.booking.model;

import com.cinema.common.exception.AppException;
import com.cinema.modules.booking.entity.Booking;
import org.springframework.http.HttpStatus;

import java.time.Duration;

public final class BookingRules {

    public static final Duration SEAT_HOLD_DURATION = Duration.ofMinutes(10);
    public static final int MAX_SEATS_PER_BOOKING = 8;
    public static final int MAX_FNB_QUANTITY_PER_LINE = 10;
    public static final int MAX_FNB_LINES_PER_BOOKING = 40;

    private BookingRules() {
    }

    public static void requireEditable(Booking booking) {
        if (booking.getOnlinePaymentReference() != null) {
            throw new AppException(
                    "Đơn đang thanh toán. Vui lòng hoàn tất hoặc hủy đơn trước khi thay đổi.",
                    HttpStatus.CONFLICT, "PAYMENT_IN_PROGRESS");
        }
    }
}
