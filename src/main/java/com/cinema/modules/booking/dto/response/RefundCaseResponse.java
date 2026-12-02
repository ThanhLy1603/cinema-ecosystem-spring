package com.cinema.modules.booking.dto.response;

import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.payment.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;

public record RefundCaseResponse(
        Long paymentId,
        String bookingCode,
        BookingStatus bookingStatus,
        String cinemaName,
        String customerName,
        String customerEmail,
        PaymentMethod paymentMethod,
        String transactionRef,
        String gatewayTransactionNo,
        BigDecimal amount,
        Instant paidAt,
        Instant refundedAt,
        String refundedByName,
        String refundReason) {
}
