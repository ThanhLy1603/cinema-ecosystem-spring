package com.cinema.modules.payment.service.interfaces;

import com.cinema.common.response.PageResponse;
import com.cinema.modules.payment.dto.response.RefundCaseRowResponse;
import com.cinema.modules.payment.dto.response.RefundedPaymentResponse;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Optional;

public interface IPaymentRefundService {

    Optional<RefundedPaymentResponse> markBookingPaymentRefunded(Long bookingId);

    PageResponse<RefundCaseRowResponse> findRefundCases(
            Collection<Long> cinemaIds, boolean resolved, String keyword, int page, int size);

    Optional<Long> findRefundCaseBookingId(Long paymentId);

    RefundedPaymentResponse completeRefundCase(
            Long paymentId, Long refundedByUserId, String reason, boolean bookingOwesRefund);

    boolean hasSuccessfulPayment(Long bookingId);

    BigDecimal sumRefundedCases(Long bookingId);
}
