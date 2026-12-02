package com.cinema.modules.promotion.repository;

import com.cinema.modules.promotion.entity.PromotionUsage;
import com.cinema.modules.promotion.enums.PromotionUsageStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PromotionUsageRepository extends JpaRepository<PromotionUsage, Long> {

    Optional<PromotionUsage> findByBookingIdAndStatusNot(Long bookingId, PromotionUsageStatus status);

    List<PromotionUsage> findByBookingIdInAndStatusNotOrderByPromotionIdAsc(
            List<Long> bookingIds, PromotionUsageStatus status);

    boolean existsByBookingIdAndStatusNot(Long bookingId, PromotionUsageStatus status);

    long countByPromotionIdAndUserIdAndStatusNotAndBookingIdNot(
            Long promotionId, Long userId, PromotionUsageStatus status, Long bookingId);
}
