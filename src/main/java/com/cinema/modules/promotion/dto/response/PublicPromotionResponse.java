package com.cinema.modules.promotion.dto.response;

import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public record PublicPromotionResponse(
        Long id,
        String code,
        String title,
        DiscountType discountType,
        BigDecimal discountValue,
        BigDecimal maxDiscountAmount,
        BigDecimal minOrderAmount,
        Instant startDate,
        Instant endDate,
        String thumbnailUrl,
        PromotionApplicationMode applicationMode,
        PromotionScope applyScope,
        Integer minTickets,
        Set<DayOfWeek> applicableDays,
        List<String> allowedCinemaNames,
        Set<MembershipTier> targetTiers,
        Integer maxUsesPerUser) {
}
