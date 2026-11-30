package com.cinema.modules.promotion.model;

import com.cinema.modules.auth.enums.MembershipTier;

import java.time.DayOfWeek;
import java.util.Set;

public record PromotionConditions(
        Integer minTickets,
        Set<DayOfWeek> applicableDays,
        Set<Long> allowedCinemaIds,
        Set<MembershipTier> targetTiers,
        Integer maxUsesPerUser,
        boolean hasUnsupportedCondition) {
}
