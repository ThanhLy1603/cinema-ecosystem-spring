package com.cinema.modules.promotion.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import com.cinema.modules.promotion.dto.request.PromotionOrder;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.entity.PromotionUsage;
import com.cinema.modules.promotion.enums.PromotionUsageStatus;
import com.cinema.modules.promotion.model.PromotionContext;
import com.cinema.modules.promotion.model.PromotionEvaluation;
import com.cinema.modules.promotion.repository.PromotionRepository;
import com.cinema.modules.promotion.repository.PromotionUsageRepository;
import com.cinema.modules.promotion.service.interfaces.IPromotionUsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PromotionUsageService implements IPromotionUsageService {

    static final String NOT_APPLICABLE_ERROR_CODE = "PROMOTION_NOT_APPLICABLE";
    private static final String OUT_OF_USES_MESSAGE = "Mã giảm giá đã hết lượt sử dụng";
    private static final String STALE_DISCOUNT_MESSAGE = "Gỡ mã rồi áp lại để cập nhật mức giảm";

    private final PromotionRepository promotionRepository;
    private final PromotionUsageRepository promotionUsageRepository;
    private final PromotionEvaluator promotionEvaluator;
    private final IUserLoyaltyService userLoyaltyService;
    private final Clock clock;

    @Transactional(readOnly = true)
    @Override
    public boolean hasActiveUsage(Long bookingId) {
        return promotionUsageRepository.existsByBookingIdAndStatusNot(bookingId, PromotionUsageStatus.RELEASED);
    }

    @Transactional
    @Override
    public AppliedPromotionResponse reserve(PromotionOrder promotionOrder, String code) {
        String normalizedCode = code.trim().toUpperCase(Locale.ROOT);
        Promotion promotion = promotionRepository.findByCodeIgnoreCase(normalizedCode).orElseThrow(
                () -> new AppException("Mã giảm giá không tồn tại", HttpStatus.NOT_FOUND, "PROMOTION_NOT_FOUND"));
        PromotionUsage activePromotionUsage = findActiveUsage(promotionOrder.bookingId()).orElse(null);
        if (activePromotionUsage != null) {
            if (!activePromotionUsage.getPromotionId().equals(promotion.getId())) {
                throw new AppException(
                        "Mỗi đơn chỉ dùng một mã, hãy gỡ mã đang dùng trước",
                        HttpStatus.CONFLICT,
                        "PROMOTION_ALREADY_APPLIED");
            }
            return toAppliedPromotionResponse(
                    promotion, activePromotionUsage.getDiscountApplied(), evaluate(promotion, promotionOrder, true));
        }
        PromotionEvaluation promotionEvaluation = evaluate(promotion, promotionOrder, false);
        if (!promotionEvaluation.eligible()) {
            throw notApplicable(promotionEvaluation.message());
        }
        if (promotionRepository.reserveUse(promotion.getId()) == 0) {
            throw notApplicable(OUT_OF_USES_MESSAGE);
        }
        PromotionUsage promotionUsage = new PromotionUsage();
        promotionUsage.setPromotionId(promotion.getId());
        promotionUsage.setUserId(promotionOrder.userId());
        promotionUsage.setBookingId(promotionOrder.bookingId());
        promotionUsage.setDiscountApplied(promotionEvaluation.discountAmount());
        promotionUsage.setStatus(PromotionUsageStatus.RESERVED);
        promotionUsage.setUsedAt(Instant.now(clock));
        promotionUsageRepository.saveAndFlush(promotionUsage);
        return toAppliedPromotionResponse(promotion, promotionEvaluation.discountAmount(), promotionEvaluation);
    }

    @Transactional
    @Override
    public Optional<AppliedPromotionResponse> reevaluate(PromotionOrder promotionOrder) {
        return findActiveUsage(promotionOrder.bookingId()).map(promotionUsage -> {
            Promotion promotion = loadPromotion(promotionUsage.getPromotionId());
            PromotionEvaluation promotionEvaluation = evaluate(promotion, promotionOrder, true);
            promotionUsage.setDiscountApplied(promotionEvaluation.discountAmount());
            promotionUsageRepository.save(promotionUsage);
            return toAppliedPromotionResponse(promotion, promotionEvaluation.discountAmount(), promotionEvaluation);
        });
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<AppliedPromotionResponse> findApplied(PromotionOrder promotionOrder) {
        return findActiveUsage(promotionOrder.bookingId()).map(promotionUsage -> {
            Promotion promotion = loadPromotion(promotionUsage.getPromotionId());
            return toAppliedPromotionResponse(
                    promotion, promotionUsage.getDiscountApplied(), evaluate(promotion, promotionOrder, true));
        });
    }

    @Transactional
    @Override
    public void release(Long bookingId) {
        findActiveUsage(bookingId).ifPresent(this::releaseUsage);
    }

    @Transactional
    @Override
    public void confirm(Long bookingId) {
        findActiveUsage(bookingId)
                .filter(promotionUsage -> promotionUsage.getStatus() == PromotionUsageStatus.RESERVED)
                .ifPresent(promotionUsage -> {
                    if (promotionUsage.getDiscountApplied().signum() <= 0) {
                        releaseUsage(promotionUsage);
                        return;
                    }
                    promotionUsage.setStatus(PromotionUsageStatus.USED);
                    promotionUsage.setUsedAt(Instant.now(clock));
                    promotionUsageRepository.save(promotionUsage);
                });
    }

    private void releaseUsage(PromotionUsage promotionUsage) {
        promotionUsage.setStatus(PromotionUsageStatus.RELEASED);
        promotionUsageRepository.saveAndFlush(promotionUsage);
        promotionRepository.releaseUse(promotionUsage.getPromotionId());
    }

    private Optional<PromotionUsage> findActiveUsage(Long bookingId) {
        return promotionUsageRepository.findByBookingIdAndStatusNot(bookingId, PromotionUsageStatus.RELEASED);
    }

    private Promotion loadPromotion(Long promotionId) {
        return promotionRepository.findById(promotionId).orElseThrow();
    }

    private PromotionEvaluation evaluate(
            Promotion promotion, PromotionOrder promotionOrder, boolean holdsReservation) {
        long userUsageCount = promotionUsageRepository.countByPromotionIdAndUserIdAndStatusNotAndBookingIdNot(
                promotion.getId(), promotionOrder.userId(), PromotionUsageStatus.RELEASED, promotionOrder.bookingId());
        return promotionEvaluator.evaluate(promotion, new PromotionContext(
                userLoyaltyService.findMembershipTier(promotionOrder.userId()).orElse(null),
                promotionOrder.cinemaId(),
                promotionOrder.showtimeStart(),
                promotionOrder.ticketCount(),
                promotionOrder.ticketAmount(),
                promotionOrder.fnbAmount(),
                Math.toIntExact(userUsageCount),
                holdsReservation,
                Instant.now(clock)));
    }

    private AppliedPromotionResponse toAppliedPromotionResponse(
            Promotion promotion, BigDecimal discountAmount, PromotionEvaluation promotionEvaluation) {
        String ineligibleReason = promotionEvaluation.message();
        if (promotionEvaluation.eligible() && discountAmount.signum() <= 0) {
            ineligibleReason = STALE_DISCOUNT_MESSAGE;
        }
        return new AppliedPromotionResponse(
                promotion.getCode(), promotion.getTitle(), discountAmount, ineligibleReason);
    }

    private static AppException notApplicable(String message) {
        return new AppException(message, HttpStatus.CONFLICT, NOT_APPLICABLE_ERROR_CODE);
    }
}
