package com.cinema.modules.promotion.service;

import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.promotion.dto.response.PublicPromotionResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.repository.PromotionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromotionPublicServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-12T03:00:00Z");

    @Mock
    private PromotionRepository promotionRepository;

    @Mock
    private ICinemaQueryService cinemaQueryService;

    private PromotionPublicService promotionPublicService;

    @BeforeEach
    void setUp() {
        promotionPublicService = new PromotionPublicService(
                promotionRepository, cinemaQueryService, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void mapsTheConditionsOfRunningPublicPromotions() {
        Promotion percentPromotion = new Promotion();
        percentPromotion.setId(1L);
        percentPromotion.setCode("TUESDAY20");
        percentPromotion.setTitle("Thứ 3 vui vẻ giảm 20%");
        percentPromotion.setDiscountType(DiscountType.PERCENT);
        percentPromotion.setDiscountValue(new BigDecimal("20.00"));
        percentPromotion.setMaxDiscountAmount(new BigDecimal("50000.00"));
        percentPromotion.setMinOrderAmount(new BigDecimal("100000.00"));
        percentPromotion.setApplyScope(PromotionScope.TICKET);
        percentPromotion.setConditions(Map.of(
                "min_tickets", 6, "applicable_days", List.of("TUESDAY"), "allowed_cinemas", List.of(3),
                "target_tiers", List.of("GOLD"), "max_uses_per_user", 2));
        percentPromotion.setStartDate(NOW.minusSeconds(3600));
        percentPromotion.setEndDate(NOW.plusSeconds(86400));
        Promotion fixedPromotion = new Promotion();
        fixedPromotion.setId(2L);
        fixedPromotion.setCode("AUTO30K");
        fixedPromotion.setApplicationMode(PromotionApplicationMode.AUTOMATIC);
        fixedPromotion.setTitle("Giảm 30.000đ");
        fixedPromotion.setDiscountType(DiscountType.FIXED_AMOUNT);
        fixedPromotion.setDiscountValue(new BigDecimal("30000.00"));
        fixedPromotion.setStartDate(NOW.minusSeconds(60));
        fixedPromotion.setEndDate(NOW.plusSeconds(60));
        when(promotionRepository.findRunningPromotions(PromotionStatus.ACTIVE, PromotionVisibility.PUBLIC, NOW))
                .thenReturn(List.of(percentPromotion, fixedPromotion));
        when(cinemaQueryService.findCinemaNames(Set.of(3L))).thenReturn(Map.of(3L, "CinemaSphere Landmark"));

        List<PublicPromotionResponse> publicPromotionResponses = promotionPublicService.findRunningPromotions();

        assertEquals(2, publicPromotionResponses.size());
        assertEquals("TUESDAY20", publicPromotionResponses.get(0).code());
        assertEquals(DiscountType.PERCENT, publicPromotionResponses.get(0).discountType());
        assertEquals(new BigDecimal("20.00"), publicPromotionResponses.get(0).discountValue());
        assertEquals(new BigDecimal("50000.00"), publicPromotionResponses.get(0).maxDiscountAmount());
        assertEquals(new BigDecimal("100000.00"), publicPromotionResponses.get(0).minOrderAmount());
        assertEquals(PromotionApplicationMode.CODE, publicPromotionResponses.getFirst().applicationMode());
        assertEquals(PromotionScope.TICKET, publicPromotionResponses.getFirst().applyScope());
        assertEquals(6, publicPromotionResponses.getFirst().minTickets());
        assertEquals(Set.of(DayOfWeek.TUESDAY), publicPromotionResponses.getFirst().applicableDays());
        assertEquals(List.of("CinemaSphere Landmark"), publicPromotionResponses.getFirst().allowedCinemaNames());
        assertEquals(Set.of(MembershipTier.GOLD), publicPromotionResponses.getFirst().targetTiers());
        assertEquals(2, publicPromotionResponses.getFirst().maxUsesPerUser());
        assertNull(publicPromotionResponses.get(1).code());
        assertEquals(PromotionApplicationMode.AUTOMATIC, publicPromotionResponses.get(1).applicationMode());
        assertNull(publicPromotionResponses.get(1).maxDiscountAmount());
        assertEquals(NOW.plusSeconds(60), publicPromotionResponses.get(1).endDate());
    }

    @Test
    void returnsAnEmptyListWhenNothingIsRunning() {
        when(promotionRepository.findRunningPromotions(PromotionStatus.ACTIVE, PromotionVisibility.PUBLIC, NOW))
                .thenReturn(List.of());

        assertEquals(List.of(), promotionPublicService.findRunningPromotions());
    }
}
