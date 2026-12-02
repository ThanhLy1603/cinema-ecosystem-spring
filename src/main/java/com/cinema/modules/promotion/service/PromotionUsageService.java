package com.cinema.modules.promotion.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import com.cinema.modules.promotion.dto.request.PromotionOrder;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.dto.response.PromotionQuoteResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.entity.PromotionUsage;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionStatus;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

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

    @Transactional(readOnly = true)
    @Override
    public PromotionQuoteResponse quote(PromotionOrder promotionOrder, String enteredCode) {
        PromotionUsage activePromotionUsage = findActiveUsage(promotionOrder.bookingId()).orElse(null);
        PromotionSelection promotionSelection = select(promotionOrder, enteredCode, activePromotionUsage, false);
        AppliedPromotionResponse appliedPromotionResponse = promotionSelection.promotion() == null ? null
                : toAppliedPromotionResponse(promotionSelection.promotion(), promotionSelection.discountAmount(), null);
        return new PromotionQuoteResponse(appliedPromotionResponse, promotionSelection.codeError(), promotionSelection.codeFound());
    }

    @Transactional
    @Override
    public Optional<AppliedPromotionResponse> reserveBest(PromotionOrder promotionOrder, String enteredCode) {
        PromotionUsage activePromotionUsage = findActiveUsage(promotionOrder.bookingId()).orElse(null);
        PromotionSelection promotionSelection = select(promotionOrder, enteredCode, activePromotionUsage, true);
        Promotion promotion = promotionSelection.promotion();
        if (promotion == null) {
            if (activePromotionUsage != null) releaseUsage(activePromotionUsage);
            return Optional.empty();
        }
        if (holdsPromotion(activePromotionUsage, promotion)) {
            activePromotionUsage.setDiscountApplied(promotionSelection.discountAmount());
            promotionUsageRepository.save(activePromotionUsage);
        } else {
            if (activePromotionUsage != null) releaseUsage(activePromotionUsage);
            reserveUse(promotionOrder, promotion, promotionSelection.discountAmount());
        }
        return Optional.of(toAppliedPromotionResponse(promotion, promotionSelection.discountAmount(), null));
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<AppliedPromotionResponse> findReserved(Long bookingId) {
        return findActiveUsage(bookingId)
                .map(promotionUsage -> toAppliedPromotionResponse(loadPromotion(promotionUsage.getPromotionId()),
                        promotionUsage.getDiscountApplied(), null));
    }

    private PromotionSelection select(
            PromotionOrder promotionOrder, String enteredCode, PromotionUsage activePromotionUsage, boolean forUpdate) {
        String normalizedCode = enteredCode == null ? null : enteredCode.trim().toUpperCase(Locale.ROOT);
        Set<Long> promotionIds = new HashSet<>(promotionRepository.findAutomaticCandidateIds(
                PromotionApplicationMode.AUTOMATIC, PromotionStatus.ACTIVE, Instant.now(clock)));
        if (normalizedCode != null) {
            promotionRepository.findPromotionIdByCode(normalizedCode).ifPresent(promotionIds::add);
        }
        if (activePromotionUsage != null) promotionIds.add(activePromotionUsage.getPromotionId());
        List<Promotion> promotions = promotionIds.isEmpty() ? List.of()
                : forUpdate ? promotionRepository.findCandidatesForUpdate(promotionIds)
                : promotionRepository.findAllById(promotionIds);
        Instant now = Instant.now(clock);
        MembershipTier membershipTier = promotions.isEmpty() ? null
                : userLoyaltyService.findMembershipTier(promotionOrder.userId()).orElse(null);
        Promotion bestPromotion = null;
        BigDecimal bestDiscount = BigDecimal.ZERO;
        boolean bestIsEnteredCode = false;
        boolean codeFound = false;
        String codeError = normalizedCode == null ? null : "Mã giảm giá không tồn tại";
        for (Promotion promotion : promotions) {
            boolean isEnteredCode = normalizedCode != null && normalizedCode.equalsIgnoreCase(promotion.getCode());
            boolean isAutomatic = promotion.getApplicationMode() == PromotionApplicationMode.AUTOMATIC;
            if (!isEnteredCode && !isAutomatic) continue;
            PromotionEvaluation promotionEvaluation = evaluate(promotion, promotionOrder,
                    holdsPromotion(activePromotionUsage, promotion), membershipTier, now);
            if (isEnteredCode) {
                codeFound = true;
                codeError = promotionEvaluation.message();
            }
            if (!promotionEvaluation.eligible()) continue;
            int comparison = promotionEvaluation.discountAmount().compareTo(bestDiscount);
            if (bestPromotion == null || comparison > 0 || (comparison == 0 && (isEnteredCode && !bestIsEnteredCode
                    || isEnteredCode == bestIsEnteredCode && promotion.getId() < bestPromotion.getId()))) {
                bestPromotion = promotion;
                bestDiscount = promotionEvaluation.discountAmount();
                bestIsEnteredCode = isEnteredCode;
            }
        }
        return new PromotionSelection(bestPromotion, bestDiscount, codeError, codeFound);
    }

    private boolean holdsPromotion(PromotionUsage promotionUsage, Promotion promotion) {
        return promotionUsage != null && promotionUsage.getPromotionId().equals(promotion.getId());
    }

    private void reserveUse(PromotionOrder promotionOrder, Promotion promotion, BigDecimal discountAmount) {
        if (promotionRepository.reserveUse(promotion.getId()) == 0) {
            throw notApplicable(OUT_OF_USES_MESSAGE);
        }
        PromotionUsage promotionUsage = new PromotionUsage();
        promotionUsage.setPromotionId(promotion.getId());
        promotionUsage.setUserId(promotionOrder.userId());
        promotionUsage.setBookingId(promotionOrder.bookingId());
        promotionUsage.setDiscountApplied(discountAmount);
        promotionUsage.setStatus(PromotionUsageStatus.RESERVED);
        promotionUsage.setUsedAt(Instant.now(clock));
        promotionUsageRepository.saveAndFlush(promotionUsage);
    }

    @Transactional
    @Override
    public Optional<AppliedPromotionResponse> reevaluate(PromotionOrder promotionOrder) {
        return findActiveUsage(promotionOrder.bookingId()).map(promotionUsage -> {
            Promotion promotion = loadPromotion(promotionUsage.getPromotionId());
            PromotionEvaluation promotionEvaluation = evaluate(promotion, promotionOrder, true);
            promotionUsage.setDiscountApplied(promotionEvaluation.discountAmount());
            promotionUsageRepository.save(promotionUsage);
            return toAppliedPromotionResponse(promotion, promotionEvaluation.discountAmount(), promotionEvaluation.message());
        });
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<AppliedPromotionResponse> findApplied(PromotionOrder promotionOrder) {
        return findActiveUsage(promotionOrder.bookingId()).map(promotionUsage -> {
            Promotion promotion = loadPromotion(promotionUsage.getPromotionId());
            PromotionEvaluation promotionEvaluation = evaluate(promotion, promotionOrder, true);
            String ineligibleReason = promotionEvaluation.eligible() && promotionUsage.getDiscountApplied().signum() <= 0
                    ? STALE_DISCOUNT_MESSAGE : promotionEvaluation.message();
            return toAppliedPromotionResponse(promotion, promotionUsage.getDiscountApplied(), ineligibleReason);
        });
    }

    @Transactional
    @Override
    public void release(Long bookingId) {
        findActiveUsage(bookingId).ifPresent(this::releaseUsage);
    }

    @Transactional
    @Override
    public void releaseExpiredBookings(List<Long> bookingIds) {
        promotionUsageRepository.findByBookingIdInAndStatusNotOrderByPromotionIdAsc(bookingIds, PromotionUsageStatus.RELEASED)
                .forEach(this::releaseUsage);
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
        return evaluate(promotion, promotionOrder, holdsReservation,
                userLoyaltyService.findMembershipTier(promotionOrder.userId()).orElse(null), Instant.now(clock));
    }

    private PromotionEvaluation evaluate(
            Promotion promotion, PromotionOrder promotionOrder, boolean holdsReservation,
            MembershipTier membershipTier, Instant now) {
        long userUsageCount = promotionUsageRepository.countByPromotionIdAndUserIdAndStatusNotAndBookingIdNot(
                promotion.getId(), promotionOrder.userId(), PromotionUsageStatus.RELEASED, promotionOrder.bookingId());
        return promotionEvaluator.evaluate(promotion, new PromotionContext(
                membershipTier,
                promotionOrder.cinemaId(),
                promotionOrder.showtimeStart(),
                promotionOrder.ticketCount(),
                promotionOrder.ticketAmount(),
                promotionOrder.fnbAmount(),
                Math.toIntExact(userUsageCount),
                holdsReservation,
                now));
    }

    private AppliedPromotionResponse toAppliedPromotionResponse(
            Promotion promotion, BigDecimal discountAmount, String ineligibleReason) {
        return new AppliedPromotionResponse(
                promotion.getCode(), promotion.getTitle(), discountAmount, ineligibleReason, promotion.getApplicationMode());
    }

    private static AppException notApplicable(String message) {
        return new AppException(message, HttpStatus.CONFLICT, NOT_APPLICABLE_ERROR_CODE);
    }

    private record PromotionSelection(
            Promotion promotion, BigDecimal discountAmount, String codeError, boolean codeFound) {
    }
}
