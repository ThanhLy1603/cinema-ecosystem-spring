package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.ratelimit.RateLimiter;
import com.cinema.modules.booking.model.BookingRules;
import com.cinema.modules.booking.dto.response.BookingPromotionResponse;
import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.repository.BookingRepository;
import com.cinema.modules.booking.service.interfaces.IBookingPromotionService;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.dto.response.PointsQuoteResponse;
import com.cinema.modules.promotion.dto.response.PromotionQuoteResponse;
import com.cinema.modules.promotion.service.interfaces.ILoyaltyService;
import com.cinema.modules.promotion.service.interfaces.IPromotionUsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class BookingPromotionService implements IBookingPromotionService {

    static final int MAX_ATTEMPTS_PER_WINDOW = 10;
    static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(1);
    private static final int POINTS_STEP = 100;

    private final BookingRepository bookingRepository;
    private final BookingAmountUpdater bookingAmountUpdater;
    private final IPromotionUsageService promotionUsageService;
    private final RateLimiter rateLimiter;
    private final Clock clock;
    private final ILoyaltyService loyaltyService;

    @Transactional
    @Override
    public BookingPromotionResponse getAppliedPromotion(Long userId, Long bookingId) {
        Booking booking = lockPendingBooking(userId, bookingId);
        if (booking.getOnlinePaymentReference() != null) {
            return toBookingPromotionResponse(booking,
                    promotionUsageService.findReserved(booking.getId()).orElse(null), null);
        }
        return toBookingPromotionResponse(booking, quote(booking, booking.getEnteredPromotionCode()));
    }

    @Transactional
    @Override
    public BookingPromotionResponse applyPromotion(Long userId, Long bookingId, String code) {
        if (!rateLimiter.tryAcquire("promotion-apply:" + userId, MAX_ATTEMPTS_PER_WINDOW, ATTEMPT_WINDOW)) {
            throw new AppException(
                    "Bạn đã thử quá nhiều mã, vui lòng đợi một phút",
                    HttpStatus.TOO_MANY_REQUESTS,
                    "TOO_MANY_PROMOTION_ATTEMPTS");
        }
        Booking booking = lockPendingBooking(userId, bookingId);
        BookingRules.requireEditable(booking);
        String normalizedCode = code.trim().toUpperCase(Locale.ROOT);
        PromotionQuoteResponse promotionQuoteResponse = quote(booking, normalizedCode);
        if (promotionQuoteResponse.codeError() != null) {
            throw new AppException(
                    promotionQuoteResponse.codeError(),
                    promotionQuoteResponse.codeFound() ? HttpStatus.CONFLICT : HttpStatus.NOT_FOUND,
                    promotionQuoteResponse.codeFound() ? "PROMOTION_NOT_APPLICABLE" : "PROMOTION_NOT_FOUND");
        }
        if (booking.getEnteredPromotionCode() != null && !normalizedCode.equals(booking.getEnteredPromotionCode())) {
            promotionUsageService.release(booking.getId());
            bookingAmountUpdater.applyAmounts(booking, booking.getTotalAmount(), BigDecimal.ZERO);
        }
        booking.setEnteredPromotionCode(normalizedCode);
        return toBookingPromotionResponse(booking, promotionQuoteResponse);
    }

    @Transactional
    @Override
    public BookingPromotionResponse removePromotion(Long userId, Long bookingId) {
        Booking booking = lockPendingBooking(userId, bookingId);
        BookingRules.requireEditable(booking);
        promotionUsageService.release(booking.getId());
        bookingAmountUpdater.applyAmounts(booking, booking.getTotalAmount(), BigDecimal.ZERO);
        booking.setEnteredPromotionCode(null);
        return toBookingPromotionResponse(booking, quote(booking, null));
    }

    @Transactional
    @Override
    public BookingPromotionResponse applyPoints(Long userId, Long bookingId, int points) {
        Booking booking = lockPendingBooking(userId, bookingId);
        BookingRules.requireEditable(booking);
        if (points % POINTS_STEP != 0) {
            throw new AppException(
                    "Số điểm đổi phải là bội số của " + POINTS_STEP, HttpStatus.BAD_REQUEST, "POINTS_STEP_INVALID");
        }
        PromotionQuoteResponse promotionQuoteResponse = quote(booking, booking.getEnteredPromotionCode());
        BigDecimal payableAmount = booking.getTotalAmount().subtract(discountOf(promotionQuoteResponse));
        int maxPoints = loyaltyService.quoteRedemption(userId, payableAmount, points).maxPoints();
        if (points > maxPoints) {
            throw new AppException(
                    maxPoints == 0 ? "Đơn này chưa đổi được điểm" : "Đơn này chỉ đổi được tối đa " + maxPoints + " điểm",
                    HttpStatus.CONFLICT,
                    "POINTS_OVER_LIMIT");
        }
        booking.setRequestedPoints(points);
        return toBookingPromotionResponse(booking, promotionQuoteResponse);
    }

    @Transactional
    @Override
    public BookingPromotionResponse removePoints(Long userId, Long bookingId) {
        Booking booking = lockPendingBooking(userId, bookingId);
        BookingRules.requireEditable(booking);
        booking.setRequestedPoints(0);
        return toBookingPromotionResponse(booking, quote(booking, booking.getEnteredPromotionCode()));
    }

    private BigDecimal discountOf(PromotionQuoteResponse promotionQuoteResponse) {
        return promotionQuoteResponse.appliedPromotion() == null
                ? BigDecimal.ZERO
                : promotionQuoteResponse.appliedPromotion().discountAmount();
    }

    private Booking lockPendingBooking(Long userId, Long bookingId) {
        Instant now = Instant.now(clock);
        return bookingRepository.findByUserIdAndStatusForUpdate(userId, BookingStatus.PENDING)
                .filter(booking -> booking.getExpiresAt().isAfter(now))
                .filter(booking -> bookingId == null || bookingId.equals(booking.getId()))
                .orElseThrow(() -> new AppException(
                        "Bạn chưa giữ ghế hoặc đã hết thời gian giữ ghế", HttpStatus.CONFLICT, "NO_PENDING_BOOKING"));
    }

    private PromotionQuoteResponse quote(Booking booking, String enteredCode) {
        return promotionUsageService.quote(bookingAmountUpdater.toPromotionOrder(booking), enteredCode);
    }

    private BookingPromotionResponse toBookingPromotionResponse(Booking booking, PromotionQuoteResponse promotionQuoteResponse) {
        return toBookingPromotionResponse(booking, promotionQuoteResponse.appliedPromotion(), promotionQuoteResponse.codeError());
    }

    private BookingPromotionResponse toBookingPromotionResponse(
            Booking booking, AppliedPromotionResponse appliedPromotionResponse, String codeError) {
        boolean paymentLocked = booking.getOnlinePaymentReference() != null;
        BigDecimal discountAmount = paymentLocked
                ? Objects.requireNonNullElse(booking.getDiscountAmount(), BigDecimal.ZERO)
                        .subtract(booking.getPointsDiscountAmount())
                : appliedPromotionResponse == null ? BigDecimal.ZERO : appliedPromotionResponse.discountAmount();
        BigDecimal payableAmount = booking.getTotalAmount().subtract(discountAmount);
        PointsQuoteResponse pointsQuoteResponse = loyaltyService.quoteRedemption(
                booking.getUserId(), payableAmount, booking.getRequestedPoints());
        int appliedPoints = paymentLocked ? booking.getRedeemedPoints() : pointsQuoteResponse.appliedPoints();
        BigDecimal pointsDiscountAmount = paymentLocked
                ? booking.getPointsDiscountAmount()
                : pointsQuoteResponse.discountAmount();
        return new BookingPromotionResponse(
                appliedPromotionResponse == null || !Objects.equals(appliedPromotionResponse.code(), booking.getEnteredPromotionCode())
                        ? null : appliedPromotionResponse.code(),
                appliedPromotionResponse == null ? null : appliedPromotionResponse.title(),
                appliedPromotionResponse == null ? null : appliedPromotionResponse.applicationMode(),
                booking.getEnteredPromotionCode(),
                discountAmount,
                codeError,
                booking.getTotalAmount(),
                paymentLocked ? booking.getFinalAmount() : payableAmount.subtract(pointsDiscountAmount),
                paymentLocked,
                pointsQuoteResponse.balance(),
                paymentLocked ? appliedPoints : pointsQuoteResponse.maxPoints(),
                booking.getRequestedPoints(),
                appliedPoints,
                pointsDiscountAmount);
    }
}
