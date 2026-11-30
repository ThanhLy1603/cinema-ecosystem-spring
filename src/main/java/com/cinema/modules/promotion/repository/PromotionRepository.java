package com.cinema.modules.promotion.repository;

import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.PromotionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    @Query("select promotion from Promotion promotion "
            + "where promotion.status = :status and promotion.startDate <= :now and promotion.endDate >= :now "
            + "and (promotion.usageLimit is null or promotion.usedCount < promotion.usageLimit) "
            + "order by promotion.endDate asc, promotion.id asc")
    List<Promotion> findRunningPromotions(@Param("status") PromotionStatus status, @Param("now") Instant now);

    List<Promotion> findAllByOrderByIdDesc();

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    Optional<Promotion> findByCodeIgnoreCase(String code);

    @Modifying
    @Query("update Promotion promotion set promotion.usedCount = promotion.usedCount + 1 "
            + "where promotion.id = :promotionId "
            + "and (promotion.usageLimit is null or promotion.usedCount < promotion.usageLimit)")
    int reserveUse(@Param("promotionId") Long promotionId);

    @Modifying
    @Query("update Promotion promotion set promotion.usedCount = promotion.usedCount - 1 "
            + "where promotion.id = :promotionId and promotion.usedCount > 0")
    int releaseUse(@Param("promotionId") Long promotionId);
}
