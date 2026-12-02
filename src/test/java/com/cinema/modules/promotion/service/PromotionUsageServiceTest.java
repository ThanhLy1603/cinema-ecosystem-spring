package com.cinema.modules.promotion.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import com.cinema.modules.promotion.dto.request.PromotionOrder;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.dto.response.PromotionQuoteResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.entity.PromotionUsage;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionUsageStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.repository.PromotionRepository;
import com.cinema.modules.promotion.repository.PromotionUsageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromotionUsageServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-05T00:00:00Z");
    private static final Long BOOKING_ID = 100L;
    private static final Long USER_ID = 5L;
    private static final Long PROMOTION_ID = 7L;
    private static final Long FAMILY_PROMOTION_ID = 17L;

    @Mock
    private PromotionRepository promotionRepository;

    @Mock
    private PromotionUsageRepository promotionUsageRepository;

    @Mock
    private IUserLoyaltyService userLoyaltyService;

    private PromotionUsageService promotionUsageService;
    private Promotion promotion;

    @BeforeEach
    void setUp() {
        promotionUsageService = new PromotionUsageService(
                promotionRepository, promotionUsageRepository, new PromotionEvaluator(), userLoyaltyService,
                Clock.fixed(NOW, ZoneOffset.UTC));
        promotion = promotion(PROMOTION_ID, "SALE", "10");
        lenient().when(promotionRepository.findPromotionIdByCode("SALE")).thenReturn(Optional.of(PROMOTION_ID));
        lenient().when(promotionRepository.findCandidatesForUpdate(Set.of(PROMOTION_ID))).thenReturn(List.of(promotion));
        lenient().when(promotionRepository.findAllById(Set.of(PROMOTION_ID))).thenReturn(List.of(promotion));
        lenient().when(promotionRepository.findById(PROMOTION_ID)).thenReturn(Optional.of(promotion));
        lenient().when(userLoyaltyService.findMembershipTier(USER_ID)).thenReturn(Optional.of(MembershipTier.STAR));
    }

    private Promotion promotion(Long id, String code, String discount) {
        Promotion candidate = new Promotion();
        candidate.setId(id);
        candidate.setCode(code);
        candidate.setTitle(code);
        candidate.setDiscountType(DiscountType.PERCENT);
        candidate.setDiscountValue(new BigDecimal(discount));
        candidate.setStartDate(NOW.minusSeconds(60));
        candidate.setEndDate(NOW.plusSeconds(3600));
        return candidate;
    }

    private Promotion familyPromotion() {
        Promotion familyPromotion = promotion(FAMILY_PROMOTION_ID, "FAMILY6_20", "20");
        familyPromotion.setApplicationMode(PromotionApplicationMode.AUTOMATIC);
        familyPromotion.setMaxDiscountAmount(new BigDecimal("120000"));
        familyPromotion.setConditions(Map.of("min_tickets", 6));
        return familyPromotion;
    }

    private void listFamilyAsAutomaticCandidate() {
        when(promotionRepository.findAutomaticCandidateIds(
                PromotionApplicationMode.AUTOMATIC, PromotionStatus.ACTIVE, NOW))
                .thenReturn(List.of(FAMILY_PROMOTION_ID));
    }

    private PromotionOrder familyOrder(int ticketCount, String ticketAmount, String fnbAmount) {
        return new PromotionOrder(BOOKING_ID, USER_ID, 1L, NOW.plusSeconds(3600), ticketCount,
                new BigDecimal(ticketAmount), new BigDecimal(fnbAmount));
    }

    private PromotionOrder order(int ticketCount) {
        return new PromotionOrder(
                BOOKING_ID, USER_ID, 1L, NOW.plusSeconds(3600), ticketCount, new BigDecimal("200000"), BigDecimal.ZERO);
    }

    private PromotionUsage givenActiveUsage(PromotionUsageStatus promotionUsageStatus, String discount) {
        PromotionUsage promotionUsage = new PromotionUsage();
        promotionUsage.setPromotionId(PROMOTION_ID);
        promotionUsage.setBookingId(BOOKING_ID);
        promotionUsage.setUserId(USER_ID);
        promotionUsage.setStatus(promotionUsageStatus);
        promotionUsage.setDiscountApplied(new BigDecimal(discount));
        when(promotionUsageRepository.findByBookingIdAndStatusNot(BOOKING_ID, PromotionUsageStatus.RELEASED))
                .thenReturn(Optional.of(promotionUsage));
        return promotionUsage;
    }

    @Test
    void reserveTakesOneUseAndStoresAReservedUsage() {
        when(promotionRepository.reserveUse(PROMOTION_ID)).thenReturn(1);

        AppliedPromotionResponse appliedPromotionResponse = promotionUsageService.reserveBest(order(2), " sale ").orElseThrow();

        ArgumentCaptor<PromotionUsage> promotionUsageCaptor = ArgumentCaptor.forClass(PromotionUsage.class);
        verify(promotionUsageRepository).saveAndFlush(promotionUsageCaptor.capture());
        assertEquals(PromotionUsageStatus.RESERVED, promotionUsageCaptor.getValue().getStatus());
        assertEquals(0, new BigDecimal("20000").compareTo(appliedPromotionResponse.discountAmount()));
        assertNull(appliedPromotionResponse.ineligibleReason());
    }

    @Test
    void reserveFailsWhenAnotherOrderTookTheLastUse() {
        when(promotionRepository.reserveUse(PROMOTION_ID)).thenReturn(0);

        AppException appException = assertThrows(
                AppException.class, () -> promotionUsageService.reserveBest(order(2), "SALE"));

        assertEquals("PROMOTION_NOT_APPLICABLE", appException.getErrorCode());
        verify(promotionUsageRepository, never()).saveAndFlush(any(PromotionUsage.class));
    }

    @Test
    void quoteReportsUnknownAndIneligibleCodesWithoutTakingAUse() {
        assertEquals("Mã giảm giá không tồn tại", promotionUsageService.quote(order(2), "NOPE").codeError());
        promotion.setConditions(Map.of("min_tickets", 3));
        assertEquals("Mã không đủ điều kiện áp dụng, cần mua tối thiểu 3 vé",
                promotionUsageService.quote(order(2), "SALE").codeError());
        verify(promotionRepository, never()).reserveUse(PROMOTION_ID);
    }

    @Test
    void reservingTheSamePromotionAgainDoesNotTakeASecondUse() {
        givenActiveUsage(PromotionUsageStatus.RESERVED, "20000");

        promotionUsageService.reserveBest(order(2), "SALE");
        verify(promotionRepository, never()).reserveUse(PROMOTION_ID);
    }

    @Test
    void familyPromotionQuotesTwentyPercentWithACapAndFallsAwayAtFiveTickets() {
        listFamilyAsAutomaticCandidate();
        when(promotionRepository.findAllById(Set.of(FAMILY_PROMOTION_ID))).thenReturn(List.of(familyPromotion()));

        PromotionQuoteResponse sixTicketQuote = promotionUsageService.quote(familyOrder(6, "540000", "0"), null);
        assertEquals("FAMILY6_20", sixTicketQuote.appliedPromotion().code());
        assertEquals(new BigDecimal("108000"), sixTicketQuote.appliedPromotion().discountAmount());
        assertEquals(new BigDecimal("120000"), promotionUsageService.quote(familyOrder(6, "540000", "80000"), null)
                .appliedPromotion().discountAmount());
        assertNull(promotionUsageService.quote(familyOrder(5, "450000", "80000"), null).appliedPromotion());
        verify(promotionRepository, never()).reserveUse(any());
    }

    @Test
    void visibilityDoesNotChangeAutomaticEligibilityAtCheckout() {
        listFamilyAsAutomaticCandidate();
        Promotion familyPromotion = familyPromotion();
        familyPromotion.setVisibility(PromotionVisibility.PRIVATE);
        when(promotionRepository.findAllById(Set.of(FAMILY_PROMOTION_ID))).thenReturn(List.of(familyPromotion));

        assertEquals("FAMILY6_20", promotionUsageService.quote(familyOrder(6, "540000", "80000"), null)
                .appliedPromotion().code());
    }

    @Test
    void onlyTheBestEligiblePromotionIsSelectedAndTheManualCodeWinsAnExactTie() {
        listFamilyAsAutomaticCandidate();
        Promotion familyPromotion = familyPromotion();
        when(promotionRepository.findAllById(Set.of(FAMILY_PROMOTION_ID, PROMOTION_ID)))
                .thenReturn(List.of(familyPromotion, promotion));

        PromotionOrder promotionOrder = familyOrder(6, "540000", "80000");
        assertEquals("FAMILY6_20", promotionUsageService.quote(promotionOrder, "SALE").appliedPromotion().code());
        promotion.setDiscountType(DiscountType.FIXED_AMOUNT);
        promotion.setDiscountValue(new BigDecimal("120000"));
        assertEquals("SALE", promotionUsageService.quote(promotionOrder, "SALE").appliedPromotion().code());
        promotion.setDiscountValue(new BigDecimal("140000"));
        assertEquals("SALE", promotionUsageService.quote(promotionOrder, "SALE").appliedPromotion().code());
    }

    @Test
    void reservationReevaluatesUsageLimitsAndFallsBackToTheEligibleCode() {
        listFamilyAsAutomaticCandidate();
        Promotion familyPromotion = familyPromotion();
        familyPromotion.setUsageLimit(1);
        familyPromotion.setUsedCount(1);
        when(promotionRepository.findCandidatesForUpdate(Set.of(FAMILY_PROMOTION_ID, PROMOTION_ID)))
                .thenReturn(List.of(promotion, familyPromotion));
        when(promotionRepository.reserveUse(PROMOTION_ID)).thenReturn(1);

        AppliedPromotionResponse appliedPromotionResponse =
                promotionUsageService.reserveBest(familyOrder(6, "540000", "80000"), "SALE").orElseThrow();

        assertEquals("SALE", appliedPromotionResponse.code());
        verify(promotionRepository, never()).reserveUse(FAMILY_PROMOTION_ID);
    }

    @Test
    void reevaluateZeroesTheDiscountWhenTheOrderStopsQualifying() {
        promotion.setConditions(Map.of("min_tickets", 2));
        PromotionUsage promotionUsage = givenActiveUsage(PromotionUsageStatus.RESERVED, "20000");

        AppliedPromotionResponse appliedPromotionResponse = promotionUsageService.reevaluate(order(1)).orElseThrow();

        assertEquals(0, promotionUsage.getDiscountApplied().signum());
        assertEquals("Mã không đủ điều kiện áp dụng, cần mua tối thiểu 2 vé", appliedPromotionResponse.ineligibleReason());
    }

    @Test
    void releaseReturnsTheUse() {
        PromotionUsage promotionUsage = givenActiveUsage(PromotionUsageStatus.USED, "20000");

        promotionUsageService.release(BOOKING_ID);

        assertEquals(PromotionUsageStatus.RELEASED, promotionUsage.getStatus());
        verify(promotionRepository).releaseUse(PROMOTION_ID);
    }

    @Test
    void confirmMarksTheUsageUsedAndKeepsTheCount() {
        PromotionUsage promotionUsage = givenActiveUsage(PromotionUsageStatus.RESERVED, "20000");

        promotionUsageService.confirm(BOOKING_ID);

        assertEquals(PromotionUsageStatus.USED, promotionUsage.getStatus());
        verify(promotionRepository, never()).releaseUse(PROMOTION_ID);
    }

    @Test
    void confirmReturnsTheUseWhenNoDiscountWasGiven() {
        PromotionUsage promotionUsage = givenActiveUsage(PromotionUsageStatus.RESERVED, "0");

        promotionUsageService.confirm(BOOKING_ID);

        assertEquals(PromotionUsageStatus.RELEASED, promotionUsage.getStatus());
        verify(promotionRepository).releaseUse(PROMOTION_ID);
    }
}
