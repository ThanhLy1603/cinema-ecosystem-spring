package com.cinema.modules.promotion.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import com.cinema.modules.promotion.dto.request.PromotionOrder;
import com.cinema.modules.promotion.dto.response.AppliedPromotionResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.entity.PromotionUsage;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionUsageStatus;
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
import java.util.Map;
import java.util.Optional;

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
        promotion = new Promotion();
        promotion.setId(PROMOTION_ID);
        promotion.setCode("SALE");
        promotion.setTitle("Sale");
        promotion.setDiscountType(DiscountType.PERCENT);
        promotion.setDiscountValue(new BigDecimal("10"));
        promotion.setStartDate(NOW.minusSeconds(60));
        promotion.setEndDate(NOW.plusSeconds(3600));
        promotion.setStatus(PromotionStatus.ACTIVE);
        lenient().when(promotionRepository.findByCodeIgnoreCase("SALE")).thenReturn(Optional.of(promotion));
        lenient().when(promotionRepository.findById(PROMOTION_ID)).thenReturn(Optional.of(promotion));
        lenient().when(userLoyaltyService.findMembershipTier(USER_ID)).thenReturn(Optional.of(MembershipTier.STAR));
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

        AppliedPromotionResponse appliedPromotionResponse = promotionUsageService.reserve(order(2), " sale ");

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
                AppException.class, () -> promotionUsageService.reserve(order(2), "SALE"));

        assertEquals("PROMOTION_NOT_APPLICABLE", appException.getErrorCode());
        verify(promotionUsageRepository, never()).saveAndFlush(any(PromotionUsage.class));
    }

    @Test
    void reserveRejectsUnknownAndIneligibleCodesWithoutTakingAUse() {
        assertEquals("PROMOTION_NOT_FOUND", assertThrows(
                AppException.class, () -> promotionUsageService.reserve(order(2), "NOPE")).getErrorCode());
        promotion.setConditions(Map.of("min_tickets", 3));
        assertEquals("PROMOTION_NOT_APPLICABLE", assertThrows(
                AppException.class, () -> promotionUsageService.reserve(order(2), "SALE")).getErrorCode());
        verify(promotionRepository, never()).reserveUse(PROMOTION_ID);
    }

    @Test
    void applyingTheSameCodeAgainDoesNotTakeASecondUseButAnotherCodeIsRefused() {
        givenActiveUsage(PromotionUsageStatus.RESERVED, "20000");

        promotionUsageService.reserve(order(2), "SALE");
        verify(promotionRepository, never()).reserveUse(PROMOTION_ID);

        Promotion otherPromotion = new Promotion();
        otherPromotion.setId(8L);
        when(promotionRepository.findByCodeIgnoreCase("OTHER")).thenReturn(Optional.of(otherPromotion));
        assertEquals("PROMOTION_ALREADY_APPLIED", assertThrows(
                AppException.class, () -> promotionUsageService.reserve(order(2), "OTHER")).getErrorCode());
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
