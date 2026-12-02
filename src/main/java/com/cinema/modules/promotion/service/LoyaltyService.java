package com.cinema.modules.promotion.service;

import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import com.cinema.modules.promotion.dto.response.PointsQuoteResponse;
import com.cinema.modules.promotion.entity.LoyaltyPointTransaction;
import com.cinema.modules.promotion.repository.LoyaltyPointTransactionRepository;
import com.cinema.modules.promotion.service.interfaces.ILoyaltyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LoyaltyService implements ILoyaltyService {

    static final String EARN_TYPE = "EARN";
    static final String REVOKE_TYPE = "REVOKE";
    static final BigDecimal EARN_RATE = new BigDecimal("0.05");
    static final BigDecimal VND_PER_POINT = BigDecimal.TEN;
    static final String REDEEM_TYPE = "REDEEM";
    static final String REDEEM_RETURN_TYPE = "REDEEM_RETURN";
    static final int POINTS_STEP = 100;
    static final BigDecimal MAX_REDEEM_RATE = new BigDecimal("0.5");

    private final LoyaltyPointTransactionRepository loyaltyPointTransactionRepository;
    private final IUserLoyaltyService userLoyaltyService;
    private final Clock clock;

    @Transactional
    @Override
    public int earnPointsForBooking(Long userId, Long bookingId, BigDecimal paidAmount) {
        if (loyaltyPointTransactionRepository.existsByBookingIdAndTransactionType(bookingId, EARN_TYPE)) {
            return 0;
        }
        int earnedPoints = paidAmount.multiply(EARN_RATE)
                .divide(VND_PER_POINT, 0, RoundingMode.DOWN)
                .intValue();
        if (earnedPoints <= 0) {
            return 0;
        }
        int balanceAfter = userLoyaltyService.addLoyaltyPoints(userId, earnedPoints);
        recordTransaction(
                userId, bookingId, earnedPoints, EARN_TYPE, balanceAfter, "Tích điểm 5% giá trị thanh toán đơn vé");
        return earnedPoints;
    }

    @Transactional
    @Override
    public int revokePointsForBooking(Long userId, Long bookingId) {
        if (loyaltyPointTransactionRepository.existsByBookingIdAndTransactionType(bookingId, REVOKE_TYPE)) {
            return 0;
        }
        int earnedPoints = loyaltyPointTransactionRepository
                .findFirstByBookingIdAndTransactionType(bookingId, EARN_TYPE)
                .map(LoyaltyPointTransaction::getPointsChange)
                .orElse(0);
        if (earnedPoints <= 0 || !userLoyaltyService.lockMember(userId)) {
            return 0;
        }
        int revokedPoints = Math.min(earnedPoints, userLoyaltyService.findLoyaltyPoints(userId));
        int balanceAfter = userLoyaltyService.addLoyaltyPoints(userId, -revokedPoints);
        recordTransaction(userId, bookingId, -revokedPoints, REVOKE_TYPE, balanceAfter,
                revokedPoints < earnedPoints
                        ? "Thu hồi điểm do hoàn tiền đơn vé, phần đã đổi không thu hồi được"
                        : "Thu hồi điểm do hoàn tiền đơn vé");
        return revokedPoints;
    }

    @Transactional(readOnly = true)
    @Override
    public PointsQuoteResponse quoteRedemption(Long userId, BigDecimal payableAmount, int requestedPoints) {
        int balance = userLoyaltyService.findLoyaltyPoints(userId);
        int cappedPoints = payableAmount.multiply(MAX_REDEEM_RATE)
                .divide(VND_PER_POINT, 0, RoundingMode.DOWN)
                .intValue();
        int maxPoints = floorToStep(Math.min(balance, cappedPoints));
        int appliedPoints = floorToStep(Math.min(requestedPoints, maxPoints));
        return new PointsQuoteResponse(
                balance, maxPoints, appliedPoints, VND_PER_POINT.multiply(BigDecimal.valueOf(appliedPoints)));
    }

    @Transactional
    @Override
    public void redeemForBooking(Long userId, Long bookingId, int points) {
        if (points <= 0) {
            return;
        }
        int balanceAfter = userLoyaltyService.redeemLoyaltyPoints(userId, points);
        recordTransaction(userId, bookingId, -points, REDEEM_TYPE, balanceAfter, "Đổi điểm khi thanh toán đơn vé");
    }

    @Transactional
    @Override
    public void returnRedeemedPoints(Long bookingId) {
        int outstandingPoints = Math.toIntExact(-loyaltyPointTransactionRepository
                .sumPointsChange(bookingId, List.of(REDEEM_TYPE, REDEEM_RETURN_TYPE)));
        if (outstandingPoints <= 0) {
            return;
        }
        Long userId = loyaltyPointTransactionRepository
                .findFirstByBookingIdAndTransactionType(bookingId, REDEEM_TYPE)
                .orElseThrow()
                .getUserId();
        int balanceAfter = userLoyaltyService.addLoyaltyPoints(userId, outstandingPoints);
        recordTransaction(userId, bookingId, outstandingPoints, REDEEM_RETURN_TYPE, balanceAfter,
                "Trả lại điểm đã đổi của đơn vé");
    }

    private int floorToStep(int points) {
        return Math.max(points, 0) / POINTS_STEP * POINTS_STEP;
    }

    private void recordTransaction(
            Long userId, Long bookingId, int pointsChange, String transactionType, int balanceAfter, String description) {
        LoyaltyPointTransaction loyaltyPointTransaction = new LoyaltyPointTransaction();
        loyaltyPointTransaction.setUserId(userId);
        loyaltyPointTransaction.setBookingId(bookingId);
        loyaltyPointTransaction.setPointsChange(pointsChange);
        loyaltyPointTransaction.setTransactionType(transactionType);
        loyaltyPointTransaction.setBalanceAfter(balanceAfter);
        loyaltyPointTransaction.setDescription(description);
        loyaltyPointTransaction.setCreatedAt(Instant.now(clock));
        loyaltyPointTransactionRepository.save(loyaltyPointTransaction);
    }
}
