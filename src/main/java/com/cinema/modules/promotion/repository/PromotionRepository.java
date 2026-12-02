package com.cinema.modules.promotion.repository;

import com.cinema.modules.promotion.entity.Promotion;
import com.cinema.modules.promotion.enums.PromotionApplicationMode;
import com.cinema.modules.promotion.enums.PromotionStatus;
import com.cinema.modules.promotion.enums.PromotionVisibility;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    @Query("select promotion from Promotion promotion "
            + "where promotion.status = :status and promotion.startDate <= :now and promotion.endDate >= :now "
            + "and promotion.visibility = :visibility "
            + "and (promotion.usageLimit is null or promotion.usedCount < promotion.usageLimit) "
            + "order by promotion.endDate asc, promotion.id asc")
    List<Promotion> findRunningPromotions(
            @Param("status") PromotionStatus status,
            @Param("visibility") PromotionVisibility visibility,
            @Param("now") Instant now);

    List<Promotion> findAllByOrderByIdDesc();

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    @Query("select promotion.id from Promotion promotion where upper(promotion.code) = upper(:code)")
    Optional<Long> findPromotionIdByCode(@Param("code") String code);

    @Query("select promotion.id from Promotion promotion where promotion.applicationMode = :applicationMode "
            + "and promotion.status = :status "
            + "and promotion.startDate <= :now and promotion.endDate >= :now "
            + "and (promotion.usageLimit is null or promotion.usedCount < promotion.usageLimit)")
    List<Long> findAutomaticCandidateIds(
            @Param("applicationMode") PromotionApplicationMode applicationMode,
            @Param("status") PromotionStatus status,
            @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select promotion from Promotion promotion where promotion.id in :promotionIds order by promotion.id")
    List<Promotion> findCandidatesForUpdate(@Param("promotionIds") Collection<Long> promotionIds);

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
