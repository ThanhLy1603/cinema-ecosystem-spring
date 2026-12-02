package com.cinema.modules.payment.dto.response;

import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.payment.enums.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;

public record RefundCaseRowResponse(
        Long paymentId,
        Long bookingId,
        String bookingCode,
        BookingStatus bookingStatus,
        Long cinemaId,
        Long userId,
        PaymentMethod paymentMethod,
        String transactionRef,
        String gatewayTransactionNo,
        BigDecimal amount,
        Instant paidAt,
        Instant refundedAt,
        Long refundedByUserId,
        String refundReason) {
}
