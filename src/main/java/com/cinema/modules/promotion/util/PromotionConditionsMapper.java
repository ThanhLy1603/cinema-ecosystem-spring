package com.cinema.modules.promotion.util;

import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.promotion.model.PromotionConditions;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

public final class PromotionConditionsMapper {

    private static final String MIN_TICKETS = "min_tickets";
    private static final String APPLICABLE_DAYS = "applicable_days";
    private static final String ALLOWED_CINEMAS = "allowed_cinemas";
    private static final String TARGET_TIERS = "target_tiers";
    private static final String MAX_USES_PER_USER = "max_uses_per_user";
    private static final Set<String> SUPPORTED_KEYS =
            Set.of(MIN_TICKETS, APPLICABLE_DAYS, ALLOWED_CINEMAS, TARGET_TIERS, MAX_USES_PER_USER);

    private PromotionConditionsMapper() {
    }

    public static PromotionConditions fromMap(Map<String, Object> conditions) {
        Map<String, Object> source = conditions == null ? Map.of() : conditions;
        Set<DayOfWeek> applicableDays = EnumSet.noneOf(DayOfWeek.class);
        Set<Long> allowedCinemaIds = new TreeSet<>();
        Set<MembershipTier> targetTiers = EnumSet.noneOf(MembershipTier.class);
        boolean unsupported = !SUPPORTED_KEYS.containsAll(source.keySet());
        unsupported |= !readValues(source.get(APPLICABLE_DAYS), applicableDays, value -> DayOfWeek.valueOf(value.toString()));
        unsupported |= !readValues(source.get(ALLOWED_CINEMAS), allowedCinemaIds, value -> ((Number) value).longValue());
        unsupported |= !readValues(source.get(TARGET_TIERS), targetTiers, value -> MembershipTier.valueOf(value.toString()));
        Integer minTickets = readCount(source.get(MIN_TICKETS));
        Integer maxUsesPerUser = readCount(source.get(MAX_USES_PER_USER));
        unsupported |= source.get(MIN_TICKETS) != null && minTickets == null;
        unsupported |= source.get(MAX_USES_PER_USER) != null && maxUsesPerUser == null;
        return new PromotionConditions(
                minTickets,
                Collections.unmodifiableSet(applicableDays),
                Collections.unmodifiableSet(allowedCinemaIds),
                Collections.unmodifiableSet(targetTiers),
                maxUsesPerUser,
                unsupported);
    }

    public static Map<String, Object> toMap(PromotionConditions promotionConditions) {
        Map<String, Object> conditions = new LinkedHashMap<>();
        if (promotionConditions.minTickets() != null) {
            conditions.put(MIN_TICKETS, promotionConditions.minTickets());
        }
        if (!promotionConditions.applicableDays().isEmpty()) {
            conditions.put(APPLICABLE_DAYS, promotionConditions.applicableDays().stream().map(Enum::name).toList());
        }
        if (!promotionConditions.allowedCinemaIds().isEmpty()) {
            conditions.put(ALLOWED_CINEMAS, promotionConditions.allowedCinemaIds().stream().toList());
        }
        if (!promotionConditions.targetTiers().isEmpty()) {
            conditions.put(TARGET_TIERS, promotionConditions.targetTiers().stream().map(Enum::name).toList());
        }
        if (promotionConditions.maxUsesPerUser() != null) {
            conditions.put(MAX_USES_PER_USER, promotionConditions.maxUsesPerUser());
        }
        return conditions.isEmpty() ? null : conditions;
    }

    private static <T> boolean readValues(Object rawValues, Set<T> values, Function<Object, T> converter) {
        if (rawValues == null) {
            return true;
        }
        if (!(rawValues instanceof Collection<?> collection)) {
            return false;
        }
        try {
            collection.forEach(value -> values.add(converter.apply(value)));
            return true;
        } catch (IllegalArgumentException | ClassCastException | NullPointerException runtimeException) {
            return false;
        }
    }

    private static Integer readCount(Object rawCount) {
        return rawCount instanceof Number number && number.intValue() > 0 ? number.intValue() : null;
    }
}
