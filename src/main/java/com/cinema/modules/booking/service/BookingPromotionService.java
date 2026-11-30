package com.cinema.modules.booking.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.ratelimit.RateLimiter;
import com.cinema.modules.booking.dto.response.BookingPromotionResponse;
import com.cinema.modules.booking.entity.Booking;
import com.cinema.modules.booking.enums.BookingStatus;
import com.cinema.modules.booking.repository.BookingRepository;
import com.cinema.modules.booking.service.interfaces.IBookingPromotionService;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.service.interfaces.IPromotionUsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class BookingPromotionService implements IBookingPromotionService {

    static final int MAX_ATTEMPTS_PER_WINDOW = 10;
    static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(1);

    private final BookingRepository bookingRepository;
    private final BookingAmountUpdater bookingAmountUpdater;
    private final IPromotionUsageService promotionUsageService;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    @Transactional
    @Override
    public BookingPromotionResponse getAppliedPromotion(Long userId) {
        Booking booking = lockPendingBooking(userId);
        return toBookingPromotionResponse(
                booking,
                promotionUsageService.findApplied(bookingAmountUpdater.toPromotionOrder(booking)).orElse(null));
    }

    @Transactional
    @Override
    public BookingPromotionResponse applyPromotion(Long userId, String code) {
        if (!rateLimiter.tryAcquire("promotion-apply:" + userId, MAX_ATTEMPTS_PER_WINDOW, ATTEMPT_WINDOW)) {
            throw new AppException(
                    "Bạn đã thử quá nhiều mã, vui lòng đợi một phút",
                    HttpStatus.TOO_MANY_REQUESTS,
                    "TOO_MANY_PROMOTION_ATTEMPTS");
        }
        Booking booking = lockPendingBooking(userId);
        AppliedPromotionResponse appliedPromotionResponse =
                promotionUsageService.reserve(bookingAmountUpdater.toPromotionOrder(booking), code);
        bookingAmountUpdater.applyAmounts(
                booking, booking.getTotalAmount(), appliedPromotionResponse.discountAmount());
        bookingRepository.save(booking);
        return toBookingPromotionResponse(booking, appliedPromotionResponse);
    }

    @Transactional
    @Override
    public BookingPromotionResponse removePromotion(Long userId) {
        Booking booking = lockPendingBooking(userId);
        promotionUsageService.release(booking.getId());
        bookingAmountUpdater.applyAmounts(booking, booking.getTotalAmount(), BigDecimal.ZERO);
        bookingRepository.save(booking);
        return toBookingPromotionResponse(booking, null);
    }

    private Booking lockPendingBooking(Long userId) {
        Instant now = Instant.now(clock);
        return bookingRepository.findByUserIdAndStatusForUpdate(userId, BookingStatus.PENDING)
                .filter(booking -> booking.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new AppException(
                        "Bạn chưa giữ ghế hoặc đã hết thời gian giữ ghế", HttpStatus.CONFLICT, "NO_PENDING_BOOKING"));
    }

    private BookingPromotionResponse toBookingPromotionResponse(
            Booking booking, AppliedPromotionResponse appliedPromotionResponse) {
        return new BookingPromotionResponse(
                appliedPromotionResponse == null ? null : appliedPromotionResponse.code(),
                appliedPromotionResponse == null ? null : appliedPromotionResponse.title(),
                booking.getDiscountAmount(),
                appliedPromotionResponse == null ? null : appliedPromotionResponse.ineligibleReason(),
                booking.getTotalAmount(),
                booking.getFinalAmount());
    }
}
