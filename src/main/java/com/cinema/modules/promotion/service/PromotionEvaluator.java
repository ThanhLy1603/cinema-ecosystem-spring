package com.cinema.modules.promotion.service;

import com.cinema.common.util.BusinessZone;
import com.cinema.common.util.VndFormatter;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionRejection;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.model.PromotionConditions;
import com.cinema.modules.promotion.model.PromotionContext;
import com.cinema.modules.promotion.model.PromotionEvaluation;
import com.cinema.modules.promotion.util.PromotionConditionsMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class PromotionEvaluator {

    private static final String PREFIX = "Mã không đủ điều kiện áp dụng, ";
    private static final BigDecimal PERCENT_BASE = BigDecimal.valueOf(100);
    private static final Map<DayOfWeek, String> DAY_LABELS = Map.of(
            DayOfWeek.MONDAY, "Thứ 2",
            DayOfWeek.TUESDAY, "Thứ 3",
            DayOfWeek.WEDNESDAY, "Thứ 4",
            DayOfWeek.THURSDAY, "Thứ 5",
            DayOfWeek.FRIDAY, "Thứ 6",
            DayOfWeek.SATURDAY, "Thứ 7",
            DayOfWeek.SUNDAY, "Chủ nhật");
    private static final Map<MembershipTier, String> TIER_LABELS = Map.of(
            MembershipTier.STAR, "Star",
            MembershipTier.GOLD, "Gold",
            MembershipTier.DIAMOND, "Diamond");

    public PromotionEvaluation evaluate(Promotion promotion, PromotionContext promotionContext) {
        PromotionConditions promotionConditions = PromotionConditionsMapper.fromMap(promotion.getConditions());
        if (promotion.getStatus() != PromotionStatus.ACTIVE) {
            return reject(PromotionRejection.INACTIVE, "Mã giảm giá đã ngừng áp dụng");
        }
        if (promotionContext.now().isBefore(promotion.getStartDate())) {
            return reject(PromotionRejection.NOT_STARTED, "Mã giảm giá chưa đến thời gian áp dụng");
        }
        if (promotionContext.now().isAfter(promotion.getEndDate())) {
            return reject(PromotionRejection.ENDED, "Mã giảm giá đã hết hạn");
        }
        int usedByOthers = promotion.getUsedCount() - (promotionContext.holdsReservation() ? 1 : 0);
        if (promotion.getUsageLimit() != null && usedByOthers >= promotion.getUsageLimit()) {
            return reject(PromotionRejection.EXHAUSTED, "Mã giảm giá đã hết lượt sử dụng");
        }
        if (promotionConditions.hasUnsupportedCondition()) {
            return reject(PromotionRejection.UNSUPPORTED_CONDITION, "Mã giảm giá đang được cập nhật, vui lòng thử mã khác");
        }
        if (promotionConditions.maxUsesPerUser() != null
                && promotionContext.userUsageCount() >= promotionConditions.maxUsesPerUser()) {
            return reject(PromotionRejection.USER_LIMIT_REACHED, "Bạn đã dùng hết lượt của mã này");
        }
        BigDecimal orderAmount = promotionContext.ticketAmount().add(promotionContext.fnbAmount());
        if (orderAmount.compareTo(promotion.getMinOrderAmount()) < 0) {
            return reject(PromotionRejection.MIN_ORDER_NOT_REACHED,
                    PREFIX + "đơn tối thiểu " + VndFormatter.format(promotion.getMinOrderAmount()));
        }
        if (promotionConditions.minTickets() != null
                && promotionContext.ticketCount() < promotionConditions.minTickets()) {
            return reject(PromotionRejection.MIN_TICKETS_NOT_REACHED,
                    PREFIX + "cần mua tối thiểu " + promotionConditions.minTickets() + " vé");
        }
        if (!promotionConditions.applicableDays().isEmpty()
                && !promotionConditions.applicableDays().contains(
                        BusinessZone.toLocalDate(promotionContext.showtimeStart()).getDayOfWeek())) {
            return reject(PromotionRejection.DAY_NOT_APPLICABLE, PREFIX + "chỉ áp dụng cho suất chiếu "
                    + promotionConditions.applicableDays().stream().map(DAY_LABELS::get).collect(Collectors.joining(", ")));
        }
        if (!promotionConditions.allowedCinemaIds().isEmpty()
                && !promotionConditions.allowedCinemaIds().contains(promotionContext.cinemaId())) {
            return reject(PromotionRejection.CINEMA_NOT_APPLICABLE, PREFIX + "không áp dụng tại cụm rạp này");
        }
        if (!promotionConditions.targetTiers().isEmpty()
                && (promotionContext.membershipTier() == null
                        || !promotionConditions.targetTiers().contains(promotionContext.membershipTier()))) {
            return reject(PromotionRejection.TIER_NOT_APPLICABLE, PREFIX + "chỉ dành cho hạng "
                    + promotionConditions.targetTiers().stream().map(TIER_LABELS::get).collect(Collectors.joining(", ")));
        }
        return discount(promotion, promotionContext, orderAmount);
    }

    private PromotionEvaluation discount(Promotion promotion, PromotionContext promotionContext, BigDecimal orderAmount) {
        BigDecimal baseAmount = switch (promotion.getApplyScope()) {
            case TICKET -> promotionContext.ticketAmount();
            case FNB -> promotionContext.fnbAmount();
            case ORDER -> orderAmount;
        };
        BigDecimal discountAmount = promotion.getDiscountType() == DiscountType.PERCENT
                ? baseAmount.multiply(promotion.getDiscountValue()).divide(PERCENT_BASE, 0, RoundingMode.DOWN)
                : promotion.getDiscountValue();
        if (promotion.getMaxDiscountAmount() != null) {
            discountAmount = discountAmount.min(promotion.getMaxDiscountAmount());
        }
        discountAmount = discountAmount.min(baseAmount);
        if (discountAmount.signum() <= 0) {
            return reject(PromotionRejection.NOTHING_TO_DISCOUNT, PREFIX + (promotion.getApplyScope() == PromotionScope.FNB
                    ? "đơn chưa có bắp nước"
                    : "đơn chưa có khoản được giảm"));
        }
        if (discountAmount.compareTo(orderAmount) >= 0) {
            return reject(PromotionRejection.ORDER_WOULD_BE_FREE, PREFIX + "giá trị đơn phải lớn hơn mức giảm");
        }
        return new PromotionEvaluation(null, null, discountAmount);
    }

    private PromotionEvaluation reject(PromotionRejection promotionRejection, String message) {
        return new PromotionEvaluation(promotionRejection, message, BigDecimal.ZERO);
    }
}
