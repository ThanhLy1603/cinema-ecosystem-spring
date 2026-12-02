package com.cinema.modules.booking.service.interfaces;

import com.cinema.modules.booking.dto.response.PayableBookingResponse;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.enums.SettlementOutcome;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface IBookingSettlementService {

    PayableBookingResponse requirePayableBooking(Long userId);

    PayableBookingResponse requireOnlinePayableBooking(Long userId);

    BigDecimal prepareOnlinePayment(
            Long bookingId, String transactionRef, Instant paymentExpiry, BigDecimal expectedFinalAmount);

    void releaseFailedOnlinePayment(Long bookingId, String transactionRef);

    SettlementOutcome settlePaidBooking(Long bookingId, BigDecimal paidAmount, String transactionRef);

    SettlementOutcome settleCounterBooking(Long bookingId, Long customerUserId, Long staffUserId);

    Optional<BookingStatus> findOwnedBookingStatus(Long bookingId, Long userId);
}
