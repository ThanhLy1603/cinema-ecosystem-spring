package com.cinema.modules.promotion.dto.response;

import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionState;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.Set;

public record AdminPromotionResponse(
        Long id,
        String code,
        String title,
        DiscountType discountType,
        BigDecimal discountValue,
        BigDecimal maxDiscountAmount,
        BigDecimal minOrderAmount,
        PromotionScope applyScope,
        Instant startDate,
        Instant endDate,
        Integer usageLimit,
        int usedCount,
        Integer minTickets,
        Set<DayOfWeek> applicableDays,
        Set<Long> allowedCinemaIds,
        Set<MembershipTier> targetTiers,
        Integer maxUsesPerUser,
        boolean hasUnsupportedCondition,
        PromotionStatus status,
        PromotionState state,
        String thumbnailUrl,
        PromotionApplicationMode applicationMode,
        PromotionVisibility visibility) {
}
