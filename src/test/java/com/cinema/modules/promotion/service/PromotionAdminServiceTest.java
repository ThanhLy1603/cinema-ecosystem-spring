package com.cinema.modules.promotion.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.audit.enums.AuditAction;
import com.cinema.modules.audit.service.PriceChangeAuditor;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.promotion.dto.request.PromotionRequest;
import com.cinema.modules.promotion.dto.response.AdminPromotionResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionState;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.repository.PromotionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromotionAdminServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-05T00:00:00Z");

    @Mock
    private PromotionRepository promotionRepository;

    @Mock
    private ICinemaQueryService cinemaQueryService;

    @Mock
    private PriceChangeAuditor priceChangeAuditor;

    private PromotionAdminService promotionAdminService;

    @BeforeEach
    void setUp() {
        promotionAdminService = new PromotionAdminService(
                promotionRepository, cinemaQueryService, priceChangeAuditor, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private PromotionRequest request(
            String code, DiscountType discountType, String value, Instant startDate, Instant endDate, Integer usageLimit,
            Set<Long> cinemaIds) {
        return new PromotionRequest(
                code, " Thứ Ba vui vẻ ", discountType, new BigDecimal(value), new BigDecimal("30000"), null,
                PromotionScope.TICKET, startDate, endDate, usageLimit, 2, Set.of(DayOfWeek.TUESDAY), cinemaIds,
                Set.of(MembershipTier.GOLD), 1, " https://cdn/a.png ", null, null);
    }

    private PromotionRequest validRequest(String code) {
        return request(code, DiscountType.PERCENT, "10", NOW, NOW.plusSeconds(86400), 100, Set.of());
    }

    private Promotion storedPromotion(int usedCount) {
        Promotion promotion = new Promotion();
        promotion.setId(7L);
        promotion.setCode("OLD");
        promotion.setTitle("Old");
        promotion.setDiscountType(DiscountType.PERCENT);
        promotion.setDiscountValue(new BigDecimal("5"));
        promotion.setStartDate(NOW.minusSeconds(86400));
        promotion.setEndDate(NOW.plusSeconds(86400));
        promotion.setUsedCount(usedCount);
        promotion.setStatus(PromotionStatus.ACTIVE);
        return promotion;
    }

    private String errorCodeOf(PromotionRequest promotionRequest) {
        return assertThrows(AppException.class, () -> promotionAdminService.createPromotion(promotionRequest))
                .getErrorCode();
    }

    @Test
    void createNormalizesTheCodeStoresConditionsAndRecordsTheAction() {
        when(promotionRepository.saveAndFlush(any(Promotion.class))).thenAnswer(invocationOnMock -> {
            Promotion promotion = invocationOnMock.getArgument(0);
            promotion.setId(7L);
            return promotion;
        });

        AdminPromotionResponse adminPromotionResponse = promotionAdminService.createPromotion(validRequest(" tue10 "));

        ArgumentCaptor<Promotion> promotionCaptor = ArgumentCaptor.forClass(Promotion.class);
        verify(promotionRepository).saveAndFlush(promotionCaptor.capture());
        Promotion promotion = promotionCaptor.getValue();
        assertEquals("TUE10", promotion.getCode());
        assertEquals("Thứ Ba vui vẻ", promotion.getTitle());
        assertEquals("https://cdn/a.png", promotion.getThumbnailUrl());
        assertEquals(BigDecimal.ZERO, promotion.getMinOrderAmount());
        assertEquals(
                Map.of("min_tickets", 2, "applicable_days", List.of("TUESDAY"), "target_tiers", List.of("GOLD"),
                        "max_uses_per_user", 1),
                promotion.getConditions());
        assertEquals(PromotionState.RUNNING, adminPromotionResponse.state());
        assertEquals(PromotionApplicationMode.CODE, adminPromotionResponse.applicationMode());
        assertEquals(PromotionVisibility.PUBLIC, adminPromotionResponse.visibility());
        verify(priceChangeAuditor).recordDetail(
                eq(AuditAction.PROMOTION_CREATED), isNull(), eq("PROMOTION"), eq(7L), anyString());
    }

    @Test
    void updateChangesVisibilityIndependentlyAndKeepsSettingsOmittedByOlderCallers() {
        Promotion promotion = storedPromotion(0);
        promotion.setApplicationMode(PromotionApplicationMode.AUTOMATIC);
        when(promotionRepository.findById(7L)).thenReturn(Optional.of(promotion));
        when(promotionRepository.saveAndFlush(promotion)).thenReturn(promotion);
        PromotionRequest promotionRequest = new PromotionRequest(
                "OLD", "Riêng tư", DiscountType.PERCENT, BigDecimal.TEN, null, null,
                PromotionScope.ORDER, NOW, NOW.plusSeconds(60), null, null, Set.of(), Set.of(), Set.of(), null,
                null, null, PromotionVisibility.PRIVATE);

        AdminPromotionResponse privatePromotionResponse = promotionAdminService.updatePromotion(7L, promotionRequest);
        AdminPromotionResponse legacyUpdateResponse = promotionAdminService.updatePromotion(7L, validRequest("OLD"));

        assertEquals(PromotionApplicationMode.AUTOMATIC, privatePromotionResponse.applicationMode());
        assertEquals(PromotionVisibility.PRIVATE, privatePromotionResponse.visibility());
        assertEquals(PromotionApplicationMode.AUTOMATIC, legacyUpdateResponse.applicationMode());
        assertEquals(PromotionVisibility.PRIVATE, legacyUpdateResponse.visibility());
    }

    @Test
    void fixedAmountDropsTheMaximumDiscount() {
        when(promotionRepository.saveAndFlush(any(Promotion.class))).thenAnswer(invocationOnMock -> invocationOnMock.getArgument(0));

        AdminPromotionResponse adminPromotionResponse = promotionAdminService.createPromotion(
                request("FLAT", DiscountType.FIXED_AMOUNT, "50000", NOW, NOW.plusSeconds(60), null, Set.of()));

        assertNull(adminPromotionResponse.maxDiscountAmount());
    }

    @Test
    void createRejectsInvalidPercentPeriodCinemaAndDuplicateCode() {
        assertEquals("INVALID_PROMOTION", errorCodeOf(
                request("A10", DiscountType.PERCENT, "101", NOW, NOW.plusSeconds(60), null, Set.of())));
        assertEquals("INVALID_PROMOTION", errorCodeOf(
                request("A10", DiscountType.PERCENT, "10", NOW.plusSeconds(60), NOW.plusSeconds(60), null, Set.of())));
        assertEquals("INVALID_PROMOTION", errorCodeOf(
                request("A10", DiscountType.PERCENT, "10", NOW.minusSeconds(120), NOW.minusSeconds(60), null, Set.of())));
        when(cinemaQueryService.findAllCinemaIds()).thenReturn(Set.of(1L));
        assertEquals("INVALID_PROMOTION", errorCodeOf(
                request("A10", DiscountType.PERCENT, "10", NOW, NOW.plusSeconds(60), null, Set.of(99L))));
        when(promotionRepository.existsByCodeIgnoreCase("A10")).thenReturn(true);
        assertEquals("PROMOTION_CODE_EXISTS", errorCodeOf(validRequest("a10")));
        verify(promotionRepository, never()).saveAndFlush(any(Promotion.class));
        verifyNoInteractions(priceChangeAuditor);
    }

    @Test
    void usedCodeCannotBeRenamedOrLimitedBelowItsUses() {
        when(promotionRepository.findById(7L)).thenReturn(Optional.of(storedPromotion(5)));

        assertEquals("INVALID_PROMOTION", assertThrows(AppException.class,
                () -> promotionAdminService.updatePromotion(7L, validRequest("NEW"))).getErrorCode());
        assertEquals("INVALID_PROMOTION", assertThrows(AppException.class, () -> promotionAdminService.updatePromotion(
                7L, request("OLD", DiscountType.PERCENT, "10", NOW, NOW.plusSeconds(60), 4, Set.of()))).getErrorCode());
    }

    @Test
    void changeStatusRecordsOnlyRealChanges() {
        when(promotionRepository.findById(7L)).thenReturn(Optional.of(storedPromotion(0)));
        when(promotionRepository.saveAndFlush(any(Promotion.class))).thenAnswer(invocationOnMock -> invocationOnMock.getArgument(0));

        promotionAdminService.changeStatus(7L, PromotionStatus.ACTIVE);
        verifyNoInteractions(priceChangeAuditor);

        AdminPromotionResponse adminPromotionResponse = promotionAdminService.changeStatus(7L, PromotionStatus.INACTIVE);

        assertEquals(PromotionState.DISABLED, adminPromotionResponse.state());
        verify(priceChangeAuditor).recordDetail(
                eq(AuditAction.PROMOTION_DEACTIVATED), isNull(), eq("PROMOTION"), eq(7L), anyString());
    }

    @Test
    void updateThumbnailChangesOnlyThePictureAndRecordsIt() {
        Promotion promotion = storedPromotion(3);
        when(promotionRepository.findById(7L)).thenReturn(Optional.of(promotion));
        when(promotionRepository.saveAndFlush(promotion)).thenReturn(promotion);

        AdminPromotionResponse adminPromotionResponse =
                promotionAdminService.updateThumbnail(7L, "https://cdn/b.png");

        assertEquals("https://cdn/b.png", adminPromotionResponse.thumbnailUrl());
        assertEquals("OLD", adminPromotionResponse.code());
        verify(priceChangeAuditor).recordDetail(
                eq(AuditAction.PROMOTION_UPDATED), isNull(), eq("PROMOTION"), eq(7L), anyString());
    }

    @Test
    void unknownPromotionIsNotFound() {
        when(promotionRepository.findById(7L)).thenReturn(Optional.empty());

        assertEquals("PROMOTION_NOT_FOUND", assertThrows(AppException.class,
                () -> promotionAdminService.changeStatus(7L, PromotionStatus.ACTIVE)).getErrorCode());
    }
}
