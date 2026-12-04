package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.booking.model.BookingRules;
import com.cinema.modules.booking.dto.message.SeatStateChange;
import com.cinema.modules.booking.dto.response.PayableBookingResponse;
import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.entity.SeatReservation;
import com.cinema.modules.booking.entity.Ticket;
import com.cinema.modules.booking.event.BookingClosedEvent;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.enums.SalesChannel;
import com.cinema.modules.booking.enums.SeatAvailability;
import com.cinema.modules.booking.enums.SeatReservationStatus;
import com.cinema.modules.booking.enums.SettlementOutcome;
import com.cinema.modules.booking.event.BookingPaidEvent;
import com.cinema.modules.booking.repository.BookingFnbDetailRepository;
import com.cinema.modules.booking.repository.BookingRepository;
import com.cinema.modules.booking.repository.SeatReservationRepository;
import com.cinema.modules.booking.repository.TicketRepository;
import com.cinema.modules.booking.service.interfaces.IBookingSettlementService;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.service.interfaces.IPromotionUsageService;
import com.cinema.modules.booking.service.interfaces.ISeatStatusBroadcaster;
import com.cinema.modules.promotion.dto.response.PointsQuoteResponse;
import com.cinema.modules.promotion.service.interfaces.ILoyaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingSettlementService implements IBookingSettlementService {

    private static final String SEATS_LOST_REASON = "ghế không còn giữ được";
    private static final String AMOUNT_CHANGED_REASON = "số tiền đã trả không khớp với đơn";

    private final BookingRepository bookingRepository;
    private final SeatReservationRepository seatReservationRepository;
    private final TicketRepository ticketRepository;
    private final BookingFnbDetailRepository bookingFnbDetailRepository;
    private final SeatGapChecker seatGapChecker;
    private final TicketCodeGenerator ticketCodeGenerator;
    private final ISeatStatusBroadcaster seatStatusBroadcaster;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;
    private final BookingAmountUpdater bookingAmountUpdater;
    private final IPromotionUsageService promotionUsageService;
    private final ILoyaltyService loyaltyService;

    @Transactional
    @Override
    public PayableBookingResponse requirePayableBooking(Long userId) {
        Booking booking = lockPayableBooking(userId);
        BookingRules.requireEditable(booking);
        assertPromotionStillApplies(booking);
        return toPayableBookingResponse(booking);
    }

    @Transactional
    @Override
    public PayableBookingResponse requireOnlinePayableBooking(Long userId) {
        return toPayableBookingResponse(lockPayableBooking(userId));
    }

    private Booking lockPayableBooking(Long userId) {
        Instant now = Instant.now(clock);
        Booking booking = bookingRepository.findByUserIdAndStatusForUpdate(userId, BookingStatus.PENDING)
                .filter(pendingBooking -> pendingBooking.getExpiresAt() != null
                        && pendingBooking.getExpiresAt().isAfter(now))
                .orElseThrow(this::noPendingBooking);
        boolean hasHeldSeats = seatReservationRepository.findByBookingIdOrderBySeatId(booking.getId()).stream()
                .anyMatch(seatReservation -> seatReservation.getStatus() == SeatReservationStatus.HELD);
        if (!hasHeldSeats) {
            throw noPendingBooking();
        }
        seatGapChecker.validateNoOrphanSeats(booking, now);
        if (booking.getFinalAmount() == null || booking.getFinalAmount().signum() <= 0) {
            throw new AppException(
                    "Giá trị đơn đặt vé không hợp lệ", HttpStatus.CONFLICT, "BOOKING_AMOUNT_INVALID");
        }
        return booking;
    }

    private PayableBookingResponse toPayableBookingResponse(Booking booking) {
        return new PayableBookingResponse(
                booking.getId(),
                booking.getBookingCode(),
                booking.getCinemaId(),
                booking.getFinalAmount(),
                booking.getExpiresAt(),
                booking.getOnlinePaymentReference(),
                booking.getOnlinePaymentExpiresAt());
    }

    @Transactional
    @Override
    public BigDecimal prepareOnlinePayment(
            Long bookingId, String transactionRef, Instant paymentExpiry, BigDecimal expectedFinalAmount) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .filter(pendingBooking -> pendingBooking.getStatus() == BookingStatus.PENDING)
                .orElseThrow(this::noPendingBooking);
        BookingRules.requireEditable(booking);
        BigDecimal discountAmount = promotionUsageService
                .reserveBest(bookingAmountUpdater.toPromotionOrder(booking), booking.getEnteredPromotionCode())
                .map(AppliedPromotionResponse::discountAmount)
                .orElse(BigDecimal.ZERO);
        if (!paymentExpiry.isAfter(Instant.now(clock))) {
            throw new AppException(
                    "Thời gian giữ ghế còn quá ít để thanh toán, vui lòng chọn lại ghế",
                    HttpStatus.CONFLICT, "HOLD_EXPIRING_SOON");
        }
        BigDecimal payableAmount = booking.getTotalAmount().subtract(discountAmount);
        PointsQuoteResponse pointsQuoteResponse = loyaltyService.quoteRedemption(
                booking.getUserId(), payableAmount, booking.getRequestedPoints());
        BigDecimal finalAmount = payableAmount.subtract(pointsQuoteResponse.discountAmount());
        if (expectedFinalAmount != null && expectedFinalAmount.compareTo(finalAmount) != 0) {
            throw new AppException(
                    "Số tiền thanh toán đã thay đổi. Vui lòng kiểm tra lại ưu đãi và tổng tiền.",
                    HttpStatus.CONFLICT, "PAYMENT_AMOUNT_CHANGED");
        }
        bookingAmountUpdater.applyAmounts(
                booking, booking.getTotalAmount(), discountAmount.add(pointsQuoteResponse.discountAmount()));
        booking.setRedeemedPoints(pointsQuoteResponse.appliedPoints());
        booking.setPointsDiscountAmount(pointsQuoteResponse.discountAmount());
        booking.setOnlinePaymentReference(transactionRef);
        booking.setOnlinePaymentExpiresAt(paymentExpiry);
        loyaltyService.redeemForBooking(booking.getUserId(), bookingId, pointsQuoteResponse.appliedPoints());
        return finalAmount;
    }

    @Transactional
    @Override
    public void releaseFailedOnlinePayment(Long bookingId, String transactionRef) {
        bookingRepository.findByIdForUpdate(bookingId)
                .filter(booking -> booking.getStatus() == BookingStatus.PENDING
                        && transactionRef.equals(booking.getOnlinePaymentReference()))
                .ifPresent(booking -> {
                    promotionUsageService.release(bookingId);
                    bookingAmountUpdater.applyAmounts(booking, booking.getTotalAmount(), BigDecimal.ZERO);
                    booking.setRedeemedPoints(0);
                    booking.setPointsDiscountAmount(BigDecimal.ZERO);
                    booking.setOnlinePaymentReference(null);
                    booking.setOnlinePaymentExpiresAt(null);
                    loyaltyService.returnRedeemedPoints(bookingId);
                });
    }

    @Transactional
    @Override
    public SettlementOutcome settlePaidBooking(Long bookingId, BigDecimal paidAmount, String transactionRef) {
        return settle(bookingId, null, paidAmount, transactionRef);
    }

    @Transactional
    @Override
    public SettlementOutcome settleCounterBooking(Long bookingId, Long customerUserId, Long staffUserId) {
        return settle(bookingId, new CounterSaleOwner(customerUserId, staffUserId), null, null);
    }

    private SettlementOutcome settle(
            Long bookingId, CounterSaleOwner counterSaleOwner, BigDecimal paidAmount, String transactionRef) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new AppException("Không tìm thấy đơn đặt vé", HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND"));
        boolean isCurrentPayment = Objects.equals(booking.getOnlinePaymentReference(), transactionRef);
        if (booking.getStatus() == BookingStatus.PAID) {
            if (!isCurrentPayment) return SettlementOutcome.REFUND_REQUIRED;
            return SettlementOutcome.ALREADY_PAID;
        }
        if (booking.getStatus() == BookingStatus.REFUNDED) {
            return isCurrentPayment ? SettlementOutcome.ALREADY_PAID : SettlementOutcome.REFUND_REQUIRED;
        }
        if (booking.getStatus() == BookingStatus.REFUND_REQUIRED) {
            return SettlementOutcome.REFUND_REQUIRED;
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            return markRefundRequired(booking, SEATS_LOST_REASON);
        }
        if (!isCurrentPayment) {
            return SettlementOutcome.REFUND_REQUIRED;
        }
        if (paidAmount != null && booking.getFinalAmount().compareTo(paidAmount) != 0) {
            return markRefundRequired(booking, AMOUNT_CHANGED_REASON);
        }
        List<SeatReservation> seatReservations = seatReservationRepository.findByBookingIdOrderBySeatId(bookingId);
        boolean allSeatsStillHeld = !seatReservations.isEmpty()
                && seatReservations.stream()
                        .allMatch(seatReservation -> seatReservation.getStatus() == SeatReservationStatus.HELD);
        if (!allSeatsStillHeld) {
            return markRefundRequired(booking, SEATS_LOST_REASON);
        }
        issueTickets(booking, seatReservations, counterSaleOwner);
        return SettlementOutcome.PAID;
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<BookingStatus> findOwnedBookingStatus(Long bookingId, Long userId) {
        return bookingRepository.findById(bookingId)
                .filter(booking -> userId.equals(booking.getUserId()))
                .map(Booking::getStatus);
    }

    private void issueTickets(
            Booking booking, List<SeatReservation> seatReservations, CounterSaleOwner counterSaleOwner) {
        seatReservationRepository.markBookedByBookingId(
                booking.getId(), SeatReservationStatus.HELD, SeatReservationStatus.BOOKED);
        BigDecimal fallbackSeatPrice = resolveFallbackSeatPrice(booking, seatReservations);
        List<Ticket> tickets = seatReservations.stream()
                .map(seatReservation -> toTicket(booking, seatReservation, fallbackSeatPrice))
                .toList();
        ticketRepository.saveAll(tickets);
        ticketRepository.flush();
        booking.setQrCode(ticketCodeGenerator.generateQrCode());
        booking.setStatus(BookingStatus.PAID);
        if (counterSaleOwner != null) {
            booking.setSalesChannel(SalesChannel.COUNTER);
            booking.setSoldByStaffUserId(counterSaleOwner.staffUserId());
            booking.setUserId(counterSaleOwner.customerUserId());
        }
        bookingRepository.save(booking);
        applicationEventPublisher.publishEvent(new BookingPaidEvent(
                booking.getId(), booking.getUserId(), booking.getBookingCode(), booking.getFinalAmount()));
        broadcastSoldAfterCommit(booking.getShowtimeId(), seatReservations);
    }

    private Ticket toTicket(Booking booking, SeatReservation seatReservation, BigDecimal fallbackSeatPrice) {
        Ticket ticket = new Ticket();
        ticket.setBookingId(booking.getId());
        ticket.setShowtimeId(seatReservation.getShowtimeId());
        ticket.setSeatId(seatReservation.getSeatId());
        ticket.setTicketCode(ticketCodeGenerator.generate());
        ticket.setPrice(seatReservation.getPrice() != null ? seatReservation.getPrice() : fallbackSeatPrice);
        return ticket;
    }

    private BigDecimal resolveFallbackSeatPrice(Booking booking, List<SeatReservation> seatReservations) {
        boolean hasMissingPrice = seatReservations.stream().anyMatch(seatReservation -> seatReservation.getPrice() == null);
        if (!hasMissingPrice) {
            return BigDecimal.ZERO;
        }
        BigDecimal fnbAmount = Objects.requireNonNullElse(
                bookingFnbDetailRepository.sumAmountByBookingId(booking.getId()), BigDecimal.ZERO);
        BigDecimal ticketAmount = Objects.requireNonNullElse(booking.getTotalAmount(), BigDecimal.ZERO).subtract(fnbAmount);
        return ticketAmount.divide(BigDecimal.valueOf(seatReservations.size()), 2, RoundingMode.HALF_UP);
    }

    private void assertPromotionStillApplies(Booking booking) {
        if (!promotionUsageService.hasActiveUsage(booking.getId())) {
            return;
        }
        promotionUsageService.findApplied(bookingAmountUpdater.toPromotionOrder(booking))
                .map(AppliedPromotionResponse::ineligibleReason)
                .ifPresent(ineligibleReason -> {
                    throw new AppException(
                            ineligibleReason + ". Hãy gỡ mã để tiếp tục thanh toán",
                            HttpStatus.CONFLICT,
                            "PROMOTION_NOT_ELIGIBLE");
                });
    }

    private SettlementOutcome markRefundRequired(Booking booking, String reason) {
        log.warn("Đơn {} đã nhận thanh toán nhưng {}, cần hoàn tiền", booking.getBookingCode(), reason);
        booking.setStatus(BookingStatus.REFUND_REQUIRED);
        bookingRepository.save(booking);
        applicationEventPublisher.publishEvent(new BookingClosedEvent(booking.getId()));
        return SettlementOutcome.REFUND_REQUIRED;
    }

    private void broadcastSoldAfterCommit(Long showtimeId, List<SeatReservation> seatReservations) {
        List<SeatStateChange> seatStateChanges = seatReservations.stream()
                .map(seatReservation -> new SeatStateChange(seatReservation.getSeatId(), SeatAvailability.SOLD))
                .toList();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                seatStatusBroadcaster.broadcast(showtimeId, seatStateChanges);
            }
        });
    }

    private AppException noPendingBooking() {
        return new AppException(
                "Bạn chưa giữ ghế hoặc đã hết thời gian giữ ghế", HttpStatus.CONFLICT, "NO_PENDING_BOOKING");
    }

    private record CounterSaleOwner(Long customerUserId, Long staffUserId) {
    }
}
