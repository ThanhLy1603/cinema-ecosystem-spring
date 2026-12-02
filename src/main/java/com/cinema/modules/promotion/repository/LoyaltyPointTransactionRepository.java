package com.cinema.modules.promotion.repository;

import com.cinema.modules.promotion.entity.LoyaltyPointTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface LoyaltyPointTransactionRepository extends JpaRepository<LoyaltyPointTransaction, Long> {

    boolean existsByBookingIdAndTransactionType(Long bookingId, String transactionType);

    Optional<LoyaltyPointTransaction> findFirstByBookingIdAndTransactionType(Long bookingId, String transactionType);

    @Query("select coalesce(sum(loyaltyPointTransaction.pointsChange), 0) "
            + "from LoyaltyPointTransaction loyaltyPointTransaction "
            + "where loyaltyPointTransaction.bookingId = :bookingId "
            + "and loyaltyPointTransaction.transactionType in :transactionTypes")
    long sumPointsChange(
            @Param("bookingId") Long bookingId, @Param("transactionTypes") Collection<String> transactionTypes);
}
