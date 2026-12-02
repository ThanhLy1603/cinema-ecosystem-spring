package com.cinema.modules.promotion.controller;

import com.cinema.common.exception.GlobalExceptionHandler;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.promotion.dto.response.PublicPromotionResponse;
import com.cinema.modules.promotion.enums.DiscountType;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionScope;
import com.cinema.modules.promotion.service.interfaces.IPromotionPublicService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PublicPromotionControllerTest {

    @Mock
    private IPromotionPublicService promotionPublicService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PublicPromotionController(promotionPublicService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void returnsRunningPromotionsInsideTheApiResponseEnvelope() throws Exception {
        when(promotionPublicService.findRunningPromotions()).thenReturn(List.of(new PublicPromotionResponse(
                1L, "TUESDAY20", "Thứ 3 giảm 20%", DiscountType.PERCENT, new BigDecimal("20.00"), null,
                new BigDecimal("100000.00"), Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z"),
                "https://cdn/tuesday.png", PromotionApplicationMode.CODE, PromotionScope.TICKET,
                2, Set.of(DayOfWeek.TUESDAY), List.of("CinemaSphere Landmark"), Set.of(MembershipTier.GOLD), 1)));

        mockMvc.perform(get("/api/v1/promotions/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].code").value("TUESDAY20"))
                .andExpect(jsonPath("$.data[0].discountType").value("PERCENT"))
                .andExpect(jsonPath("$.data[0].discountValue").value(20.0))
                .andExpect(jsonPath("$.data[0].applicationMode").value("CODE"))
                .andExpect(jsonPath("$.data[0].applyScope").value("TICKET"))
                .andExpect(jsonPath("$.data[0].minTickets").value(2))
                .andExpect(jsonPath("$.data[0].applicableDays[0]").value("TUESDAY"))
                .andExpect(jsonPath("$.data[0].allowedCinemaNames[0]").value("CinemaSphere Landmark"))
                .andExpect(jsonPath("$.data[0].targetTiers[0]").value("GOLD"))
                .andExpect(jsonPath("$.data[0].maxUsesPerUser").value(1))
                .andExpect(jsonPath("$.data[0].thumbnailUrl").value("https://cdn/tuesday.png"));
    }
}
