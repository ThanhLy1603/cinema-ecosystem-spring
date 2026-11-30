package com.cinema.modules.promotion.service;

import com.cinema.common.util.BusinessZone;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionRejection;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.model.PromotionContext;
import com.cinema.modules.promotion.model.PromotionEvaluation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PromotionEvaluatorTest {

    private static final Instant NOW = Instant.parse("2026-01-05T00:00:00Z");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 1, 6);
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 1, 7);

    private final PromotionEvaluator promotionEvaluator = new PromotionEvaluator();

    private Promotion promotion(DiscountType discountType, String value) {
        Promotion promotion = new Promotion();
        promotion.setCode("SALE");
        promotion.setTitle("Sale");
        promotion.setDiscountType(discountType);
        promotion.setDiscountValue(new BigDecimal(value));
        promotion.setApplyScope(PromotionScope.ORDER);
        promotion.setStartDate(NOW.minusSeconds(86400));
        promotion.setEndDate(NOW.plusSeconds(86400 * 30));
        promotion.setStatus(PromotionStatus.ACTIVE);
        return promotion;
    }

    private PromotionContext context(
            MembershipTier membershipTier, Long cinemaId, LocalDate showDate, int ticketCount, String tickets, String fnb,
            int userUsageCount) {
        return new PromotionContext(
                membershipTier, cinemaId, BusinessZone.toInstant(showDate, LocalTime.of(0, 30)), ticketCount,
                new BigDecimal(tickets), new BigDecimal(fnb), userUsageCount, false, NOW);
    }

    private PromotionContext defaultContext() {
        return context(MembershipTier.GOLD, 1L, TUESDAY, 2, "200000", "100000", 0);
    }

    private PromotionRejection rejectionOf(Promotion promotion, PromotionContext promotionContext) {
        return promotionEvaluator.evaluate(promotion, promotionContext).rejection();
    }

    private void assertDiscount(String expected, Promotion promotion, PromotionContext promotionContext) {
        PromotionEvaluation promotionEvaluation = promotionEvaluator.evaluate(promotion, promotionContext);
        assertTrue(promotionEvaluation.eligible(), promotionEvaluation.message());
        assertEquals(0, new BigDecimal(expected).compareTo(promotionEvaluation.discountAmount()));
    }

    @Test
    void discountFollowsTheChosenScope() {
        Promotion promotion = promotion(DiscountType.PERCENT, "10");
        assertDiscount("30000", promotion, defaultContext());
        promotion.setApplyScope(PromotionScope.TICKET);
        assertDiscount("20000", promotion, defaultContext());
        promotion.setApplyScope(PromotionScope.FNB);
        assertDiscount("10000", promotion, defaultContext());
    }

    @Test
    void percentDiscountRoundsDownToWholeDongAndRespectsTheCap() {
        Promotion promotion = promotion(DiscountType.PERCENT, "15");
        assertDiscount("1499", promotion, context(MembershipTier.STAR, 1L, TUESDAY, 1, "9999", "0", 0));
        promotion.setMaxDiscountAmount(new BigDecimal("25000"));
        assertDiscount("25000", promotion, defaultContext());
    }

    @Test
    void fixedDiscountNeverExceedsItsBase() {
        Promotion promotion = promotion(DiscountType.FIXED_AMOUNT, "150000");
        promotion.setApplyScope(PromotionScope.FNB);
        assertDiscount("100000", promotion, defaultContext());
    }

    @Test
    void rejectsWhenNothingCanBeDiscountedOrTheOrderWouldBeFree() {
        Promotion fnbPromotion = promotion(DiscountType.PERCENT, "10");
        fnbPromotion.setApplyScope(PromotionScope.FNB);
        assertEquals(PromotionRejection.NOTHING_TO_DISCOUNT,
                rejectionOf(fnbPromotion, context(MembershipTier.GOLD, 1L, TUESDAY, 2, "200000", "0", 0)));
        assertEquals(PromotionRejection.ORDER_WOULD_BE_FREE,
                rejectionOf(promotion(DiscountType.FIXED_AMOUNT, "500000"), defaultContext()));
        assertEquals(PromotionRejection.ORDER_WOULD_BE_FREE,
                rejectionOf(promotion(DiscountType.PERCENT, "100"), defaultContext()));
    }

    @Test
    void rejectsByStatusPeriodAndRemainingUses() {
        Promotion inactivePromotion = promotion(DiscountType.PERCENT, "10");
        inactivePromotion.setStatus(PromotionStatus.INACTIVE);
        assertEquals(PromotionRejection.INACTIVE, rejectionOf(inactivePromotion, defaultContext()));
        Promotion futurePromotion = promotion(DiscountType.PERCENT, "10");
        futurePromotion.setStartDate(NOW.plusSeconds(60));
        assertEquals(PromotionRejection.NOT_STARTED, rejectionOf(futurePromotion, defaultContext()));
        Promotion endedPromotion = promotion(DiscountType.PERCENT, "10");
        endedPromotion.setEndDate(NOW.minusSeconds(60));
        assertEquals(PromotionRejection.ENDED, rejectionOf(endedPromotion, defaultContext()));
        Promotion exhaustedPromotion = promotion(DiscountType.PERCENT, "10");
        exhaustedPromotion.setUsageLimit(5);
        exhaustedPromotion.setUsedCount(5);
        assertEquals(PromotionRejection.EXHAUSTED, rejectionOf(exhaustedPromotion, defaultContext()));
    }

    @Test
    void theOrderAlreadyHoldingTheLastUseStillQualifies() {
        Promotion promotion = promotion(DiscountType.PERCENT, "10");
        promotion.setUsageLimit(1);
        promotion.setUsedCount(1);
        PromotionContext promotionContext = new PromotionContext(
                MembershipTier.GOLD, 1L, NOW, 2, new BigDecimal("200000"), BigDecimal.ZERO, 0, true, NOW);

        assertDiscount("20000", promotion, promotionContext);
    }

    @Test
    void rejectsByMinimumOrderMinimumTicketsAndPerUserLimit() {
        Promotion minimumOrderPromotion = promotion(DiscountType.PERCENT, "10");
        minimumOrderPromotion.setMinOrderAmount(new BigDecimal("300001"));
        assertEquals(PromotionRejection.MIN_ORDER_NOT_REACHED, rejectionOf(minimumOrderPromotion, defaultContext()));
        Promotion ticketPromotion = promotion(DiscountType.PERCENT, "10");
        ticketPromotion.setConditions(Map.of("min_tickets", 3));
        assertEquals(PromotionRejection.MIN_TICKETS_NOT_REACHED, rejectionOf(ticketPromotion, defaultContext()));
        Promotion oncePromotion = promotion(DiscountType.PERCENT, "10");
        oncePromotion.setConditions(Map.of("max_uses_per_user", 1));
        assertEquals(PromotionRejection.USER_LIMIT_REACHED,
                rejectionOf(oncePromotion, context(MembershipTier.GOLD, 1L, TUESDAY, 2, "200000", "0", 1)));
    }

    @Test
    void tuesdayGoldCodeRejectsStarOnWednesdayAndAcceptsGoldOnTuesday() {
        Promotion promotion = promotion(DiscountType.PERCENT, "10");
        promotion.setConditions(Map.of("applicable_days", List.of("TUESDAY"), "target_tiers", List.of("GOLD")));

        PromotionEvaluation wednesdayEvaluation = promotionEvaluator.evaluate(
                promotion, context(MembershipTier.STAR, 1L, WEDNESDAY, 2, "200000", "0", 0));

        assertEquals(PromotionRejection.DAY_NOT_APPLICABLE, wednesdayEvaluation.rejection());
        assertTrue(wednesdayEvaluation.message().startsWith("Mã không đủ điều kiện áp dụng"));
        assertEquals(PromotionRejection.TIER_NOT_APPLICABLE,
                rejectionOf(promotion, context(MembershipTier.STAR, 1L, TUESDAY, 2, "200000", "0", 0)));
        assertEquals(PromotionRejection.TIER_NOT_APPLICABLE,
                rejectionOf(promotion, context(null, 1L, TUESDAY, 2, "200000", "0", 0)));
        assertDiscount("20000", promotion, context(MembershipTier.GOLD, 1L, TUESDAY, 2, "200000", "0", 0));
    }

    @Test
    void rejectsCinemasOutsideTheAllowedList() {
        Promotion promotion = promotion(DiscountType.PERCENT, "10");
        promotion.setConditions(Map.of("allowed_cinemas", List.of(2, 3)));
        assertEquals(PromotionRejection.CINEMA_NOT_APPLICABLE, rejectionOf(promotion, defaultContext()));
        assertDiscount("20000", promotion, context(MembershipTier.GOLD, 3L, TUESDAY, 2, "200000", "0", 0));
    }

    @Test
    void failsClosedOnConditionsItCannotUnderstand() {
        Promotion unknownKeyPromotion = promotion(DiscountType.PERCENT, "10");
        unknownKeyPromotion.setConditions(Map.of("apply_days", List.of(2)));
        assertEquals(PromotionRejection.UNSUPPORTED_CONDITION, rejectionOf(unknownKeyPromotion, defaultContext()));
        Promotion badValuePromotion = promotion(DiscountType.PERCENT, "10");
        badValuePromotion.setConditions(Map.of("applicable_days", List.of("FUNDAY")));
        assertEquals(PromotionRejection.UNSUPPORTED_CONDITION, rejectionOf(badValuePromotion, defaultContext()));
    }
}
