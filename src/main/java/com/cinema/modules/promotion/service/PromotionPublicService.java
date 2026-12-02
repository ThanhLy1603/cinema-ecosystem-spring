package com.cinema.modules.promotion.service;

import com.cinema.modules.cinema.service.interfaces.ICinemaQueryService;
import com.cinema.modules.promotion.dto.response.PublicPromotionResponse;
import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import com.cinema.modules.promotion.model.PromotionConditions;
import com.cinema.modules.promotion.repository.PromotionRepository;
import com.cinema.modules.promotion.service.interfaces.IPromotionPublicService;
import com.cinema.modules.promotion.util.PromotionConditionsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PromotionPublicService implements IPromotionPublicService {

    private final PromotionRepository promotionRepository;
    private final ICinemaQueryService cinemaQueryService;
    private final Clock clock;

    @Transactional(readOnly = true)
    @Override
    public List<PublicPromotionResponse> findRunningPromotions() {
        List<Promotion> promotions = promotionRepository.findRunningPromotions(
                PromotionStatus.ACTIVE, PromotionVisibility.PUBLIC, Instant.now(clock));
        Set<Long> cinemaIds = promotions.stream()
                .flatMap(promotion -> PromotionConditionsMapper.fromMap(promotion.getConditions()).allowedCinemaIds().stream())
                .collect(Collectors.toSet());
        Map<Long, String> cinemaNames = cinemaQueryService.findCinemaNames(cinemaIds);
        return promotions.stream()
                .map(promotion -> toPublicPromotionResponse(promotion, cinemaNames))
                .toList();
    }

    private PublicPromotionResponse toPublicPromotionResponse(Promotion promotion, Map<Long, String> cinemaNames) {
        PromotionConditions promotionConditions = PromotionConditionsMapper.fromMap(promotion.getConditions());
        List<String> allowedCinemaNames = promotionConditions.allowedCinemaIds().stream()
                .map(cinemaId -> cinemaNames.getOrDefault(cinemaId, "Rạp số " + cinemaId))
                .sorted()
                .toList();
        return new PublicPromotionResponse(
                promotion.getId(),
                promotion.getApplicationMode() == PromotionApplicationMode.CODE ? promotion.getCode() : null,
                promotion.getTitle(),
                promotion.getDiscountType(),
                promotion.getDiscountValue(),
                promotion.getMaxDiscountAmount(),
                promotion.getMinOrderAmount(),
                promotion.getStartDate(),
                promotion.getEndDate(),
                promotion.getThumbnailUrl(),
                promotion.getApplicationMode(),
                promotion.getApplyScope(),
                promotionConditions.minTickets(),
                promotionConditions.applicableDays(),
                allowedCinemaNames,
                promotionConditions.targetTiers(),
                promotionConditions.maxUsesPerUser());
    }
}
