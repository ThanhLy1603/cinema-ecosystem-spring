package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.response.PageResponse;
import com.cinema.modules.audit.enums.AuditAction;
import com.cinema.modules.audit.service.interfaces.IAuditLogService;
import com.cinema.modules.auth.dto.response.UserContactResponse;
import com.cinema.modules.auth.scope.CinemaScope;
import com.cinema.modules.auth.scope.CinemaScopeResolver;
import com.cinema.modules.auth.service.interfaces.IBranchAccessService;
import com.cinema.modules.auth.service.interfaces.IUserQueryService;
import com.cinema.modules.booking.dto.response.RefundCaseResponse;
import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.entity.BookingRefund;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.repository.BookingRefundRepository;
import com.cinema.modules.booking.repository.BookingRepository;
import com.cinema.modules.booking.service.interfaces.IRefundCaseService;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.payment.dto.response.RefundCaseRowResponse;
import com.cinema.modules.payment.dto.response.RefundedPaymentResponse;
import com.cinema.modules.payment.service.interfaces.IPaymentRefundService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class RefundCaseService implements IRefundCaseService {

    private final BookingRepository bookingRepository;
    private final BookingRefundRepository bookingRefundRepository;
    private final IPaymentRefundService paymentRefundService;
    private final IBranchAccessService branchAccessService;
    private final CinemaScopeResolver cinemaScopeResolver;
    private final ICinemaQueryService cinemaQueryService;
    private final IUserQueryService userQueryService;
    private final IAuditLogService auditLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    @Override
    public PageResponse<RefundCaseResponse> findRefundCases(
            Long managerUserId, Long cinemaId, boolean resolved, String keyword, int page, int size) {
        CinemaScope cinemaScope = cinemaScopeResolver.resolve(managerUserId, cinemaId);
        PageResponse<RefundCaseRowResponse> pageResponse = paymentRefundService.findRefundCases(
                cinemaScope.allCinemas() ? null : cinemaScope.cinemaIds(), resolved, keyword, page, size);
        List<RefundCaseRowResponse> refundCaseRowResponses = pageResponse.content();
        Map<Long, String> cinemaNames = cinemaQueryService.findCinemaNames(
                refundCaseRowResponses.stream().map(RefundCaseRowResponse::cinemaId).distinct().toList());
        Map<Long, UserContactResponse> userContactResponses = findUserContacts(refundCaseRowResponses);
        return new PageResponse<>(
                refundCaseRowResponses.stream()
                        .map(refundCaseRowResponse -> toRefundCaseResponse(
                                refundCaseRowResponse, cinemaNames, userContactResponses))
                        .toList(),
                pageResponse.page(),
                pageResponse.size(),
                pageResponse.totalElements(),
                pageResponse.totalPages());
    }

    @Transactional
    @Override
    public void completeRefundCase(Long managerUserId, Long paymentId, String reason) {
        Booking booking = paymentRefundService.findRefundCaseBookingId(paymentId)
                .flatMap(bookingRepository::findByIdForUpdate)
                .orElseThrow(() -> new AppException(
                        "Không tìm thấy giao dịch", HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND"));
        branchAccessService.assertCanAccessCinema(managerUserId, booking.getCinemaId());
        boolean bookingAwaitingRefund = booking.getStatus() == BookingStatus.REFUND_REQUIRED;
        RefundedPaymentResponse refundedPaymentResponse = paymentRefundService.completeRefundCase(
                paymentId, managerUserId, reason,
                bookingAwaitingRefund || booking.getStatus() == BookingStatus.REFUNDED);
        if (bookingAwaitingRefund && !paymentRefundService.hasSuccessfulPayment(booking.getId())) {
            closeBooking(booking, refundedPaymentResponse, managerUserId, reason);
        }
        auditLogService.record(managerUserId, booking.getCinemaId(), AuditAction.REFUND_TRANSACTION, "BOOKING",
                booking.getBookingCode(),
                refundedPaymentResponse.amount().toPlainString() + " | giao dịch " + paymentId + " | " + reason);
    }

    private void closeBooking(
            Booking booking, RefundedPaymentResponse refundedPaymentResponse, Long managerUserId, String reason) {
        booking.setStatus(BookingStatus.REFUNDED);
        bookingRepository.save(booking);
        if (bookingRefundRepository.findByBookingId(booking.getId()).isPresent()) {
            return;
        }
        BookingRefund bookingRefund = new BookingRefund();
        bookingRefund.setBookingId(booking.getId());
        bookingRefund.setAmount(paymentRefundService.sumRefundedCases(booking.getId()));
        bookingRefund.setPaymentMethod(refundedPaymentResponse.paymentMethod().name());
        bookingRefund.setReason(reason);
        bookingRefund.setRefundedByUserId(managerUserId);
        bookingRefund.setCreatedAt(Instant.now(clock));
        bookingRefundRepository.save(bookingRefund);
    }

    private Map<Long, UserContactResponse> findUserContacts(List<RefundCaseRowResponse> refundCaseRowResponses) {
        Map<Long, UserContactResponse> userContactResponses = new HashMap<>();
        refundCaseRowResponses.stream()
                .flatMap(refundCaseRowResponse ->
                        Stream.of(refundCaseRowResponse.userId(), refundCaseRowResponse.refundedByUserId()))
                .filter(Objects::nonNull)
                .distinct()
                .forEach(userId -> userQueryService.findContact(userId)
                        .ifPresent(userContactResponse -> userContactResponses.put(userId, userContactResponse)));
        return userContactResponses;
    }

    private RefundCaseResponse toRefundCaseResponse(
            RefundCaseRowResponse refundCaseRowResponse,
            Map<Long, String> cinemaNames,
            Map<Long, UserContactResponse> userContactResponses) {
        UserContactResponse customerContactResponse = userContactResponses.get(refundCaseRowResponse.userId());
        UserContactResponse managerContactResponse =
                userContactResponses.get(refundCaseRowResponse.refundedByUserId());
        return new RefundCaseResponse(
                refundCaseRowResponse.paymentId(),
                refundCaseRowResponse.bookingCode(),
                refundCaseRowResponse.bookingStatus(),
                cinemaNames.get(refundCaseRowResponse.cinemaId()),
                customerContactResponse == null ? null : customerContactResponse.fullName(),
                customerContactResponse == null ? null : customerContactResponse.email(),
                refundCaseRowResponse.paymentMethod(),
                refundCaseRowResponse.transactionRef(),
                refundCaseRowResponse.gatewayTransactionNo(),
                refundCaseRowResponse.amount(),
                refundCaseRowResponse.paidAt(),
                refundCaseRowResponse.refundedAt(),
                managerContactResponse == null ? null : managerContactResponse.fullName(),
                refundCaseRowResponse.refundReason());
    }
}
