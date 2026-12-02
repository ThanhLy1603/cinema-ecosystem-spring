package com.cinema.modules.payment.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.payment.dto.response.RefundCaseRowResponse;
import com.cinema.modules.payment.dto.response.RefundedPaymentResponse;
import com.cinema.modules.payment.entity.Payment;
import com.cinema.modules.payment.enums.PaymentMethod;
import com.cinema.modules.payment.enums.PaymentStatus;
import com.cinema.modules.payment.repository.PaymentRepository;
import com.cinema.modules.payment.service.interfaces.IPaymentRefundService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentRefundService implements IPaymentRefundService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String OUTSTANDING_CONDITION = "p.status = 'SUCCESS' "
            + "and (p.response_data ->> 'refundRequired' = 'true' or b.status in ('REFUND_REQUIRED', 'REFUNDED'))";
    private static final String RESOLVED_CONDITION =
            "p.status = 'REFUNDED' and p.response_data ->> 'refundRequired' = 'true'";

    private final PaymentRepository paymentRepository;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final Clock clock;

    @Transactional
    @Override
    public Optional<RefundedPaymentResponse> markBookingPaymentRefunded(Long bookingId) {
        return paymentRepository.findByBookingIdAndStatusOrderByIdDesc(bookingId, PaymentStatus.SUCCESS).stream()
                .filter(payment -> !payment.isRefundRequired())
                .findFirst()
                .map(payment -> {
                    payment.setStatus(PaymentStatus.REFUNDED);
                    paymentRepository.save(payment);
                    return new RefundedPaymentResponse(payment.getPaymentMethod(), payment.getAmount());
                });
    }

    @Transactional(readOnly = true)
    @Override
    public PageResponse<RefundCaseRowResponse> findRefundCases(
            Collection<Long> cinemaIds, boolean resolved, String keyword, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        if (cinemaIds != null && cinemaIds.isEmpty()) {
            return new PageResponse<>(List.of(), safePage, safeSize, 0, 0);
        }
        MapSqlParameterSource parameters = new MapSqlParameterSource();
        StringBuilder from = new StringBuilder("from payments p join bookings b on b.id = p.booking_id where ")
                .append(resolved ? RESOLVED_CONDITION : OUTSTANDING_CONDITION);
        if (cinemaIds != null) {
            from.append(" and b.cinema_id in (:cinemaIds)");
            parameters.addValue("cinemaIds", cinemaIds);
        }
        if (keyword != null && !keyword.isBlank()) {
            from.append(" and (strpos(upper(b.booking_code), :keyword) > 0 "
                    + "or strpos(upper(p.transaction_ref), :keyword) > 0)");
            parameters.addValue("keyword", keyword.trim().toUpperCase(Locale.ROOT));
        }
        long totalElements = Objects.requireNonNullElse(
                namedParameterJdbcTemplate.queryForObject("select count(*) " + from, parameters, Long.class), 0L);
        parameters.addValue("limit", safeSize).addValue("offset", (long) safePage * safeSize);
        List<RefundCaseRowResponse> refundCaseRowResponses = namedParameterJdbcTemplate.query(
                "select p.id as payment_id, b.id as booking_id, b.booking_code, b.status as booking_status, "
                        + "b.cinema_id, b.user_id, p.payment_method, p.transaction_ref, "
                        + "p.response_data ->> 'vnp_TransactionNo' as gateway_transaction_no, p.amount, p.paid_at, "
                        + "p.refunded_at, p.refunded_by_user_id, p.refund_reason "
                        + from
                        + (resolved ? " order by p.refunded_at desc, p.id desc" : " order by p.paid_at asc, p.id asc")
                        + " limit :limit offset :offset",
                parameters,
                (resultSet, rowNumber) -> toRefundCaseRow(resultSet));
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        return new PageResponse<>(refundCaseRowResponses, safePage, safeSize, totalElements, totalPages);
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<Long> findRefundCaseBookingId(Long paymentId) {
        return paymentRepository.findBookingIdByPaymentId(paymentId);
    }

    @Transactional
    @Override
    public RefundedPaymentResponse completeRefundCase(
            Long paymentId, Long refundedByUserId, String reason, boolean bookingOwesRefund) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElseThrow();
        if (payment.getStatus() != PaymentStatus.SUCCESS || !(payment.isRefundRequired() || bookingOwesRefund)) {
            throw new AppException(
                    "Giao dịch này không còn chờ hoàn tiền", HttpStatus.CONFLICT, "REFUND_CASE_NOT_OUTSTANDING");
        }
        payment.markRefundRequired();
        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setRefundedAt(Instant.now(clock));
        payment.setRefundedByUserId(refundedByUserId);
        payment.setRefundReason(reason);
        paymentRepository.saveAndFlush(payment);
        return new RefundedPaymentResponse(payment.getPaymentMethod(), payment.getAmount());
    }

    @Transactional(readOnly = true)
    @Override
    public boolean hasSuccessfulPayment(Long bookingId) {
        return paymentRepository.existsByBookingIdAndStatus(bookingId, PaymentStatus.SUCCESS);
    }

    @Transactional(readOnly = true)
    @Override
    public BigDecimal sumRefundedCases(Long bookingId) {
        return paymentRepository.findByBookingIdAndStatusOrderByIdDesc(bookingId, PaymentStatus.REFUNDED).stream()
                .filter(Payment::isRefundRequired)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private RefundCaseRowResponse toRefundCaseRow(ResultSet resultSet) throws SQLException {
        return new RefundCaseRowResponse(
                resultSet.getLong("payment_id"),
                resultSet.getLong("booking_id"),
                resultSet.getString("booking_code"),
                BookingStatus.valueOf(resultSet.getString("booking_status")),
                resultSet.getLong("cinema_id"),
                resultSet.getObject("user_id", Long.class),
                PaymentMethod.valueOf(resultSet.getString("payment_method")),
                resultSet.getString("transaction_ref"),
                resultSet.getString("gateway_transaction_no"),
                resultSet.getBigDecimal("amount"),
                toInstant(resultSet.getTimestamp("paid_at")),
                toInstant(resultSet.getTimestamp("refunded_at")),
                resultSet.getObject("refunded_by_user_id", Long.class),
                resultSet.getString("refund_reason"));
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
