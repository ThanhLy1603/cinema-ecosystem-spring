package com.cinema.modules.promotion.service;

import com.cinema.common.util.BusinessZone;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import com.cinema.modules.booking.service.interfaces.IMemberSpendingQueryService;
import com.cinema.modules.promotion.service.interfaces.IMembershipTierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class MembershipTierService implements IMembershipTierService {

    static final BigDecimal GOLD_THRESHOLD = new BigDecimal("2000000");
    static final BigDecimal DIAMOND_THRESHOLD = new BigDecimal("5000000");

    private final IUserLoyaltyService userLoyaltyService;
    private final IMemberSpendingQueryService memberSpendingQueryService;
    private final Clock clock;

    @Transactional
    @Override
    public void refreshTier(Long userId) {
        if (!userLoyaltyService.lockMember(userId)) {
            return;
        }
        int currentYear = currentYear();
        BigDecimal qualifyingAmount = sumSpending(userId, currentYear).max(sumSpending(userId, currentYear - 1));
        MembershipTier membershipTier = tierFor(qualifyingAmount);
        if (userLoyaltyService.updateMembershipTier(userId, membershipTier)) {
            log.info("Người dùng {} chuyển sang hạng {}", userId, membershipTier);
        }
    }

    @Transactional(readOnly = true)
    @Override
    public Set<Long> findMembersToReview() {
        int currentYear = currentYear();
        Set<Long> userIds = new HashSet<>(userLoyaltyService.findUpgradedMemberIds());
        userIds.addAll(memberSpendingQueryService.findPayingUserIds(
                startOfYear(currentYear - 1), startOfYear(currentYear + 1)));
        return userIds;
    }

    private BigDecimal sumSpending(Long userId, int year) {
        return memberSpendingQueryService.sumPaidAmount(userId, startOfYear(year), startOfYear(year + 1));
    }

    private int currentYear() {
        return BusinessZone.toLocalDate(Instant.now(clock)).getYear();
    }

    private Instant startOfYear(int year) {
        return BusinessZone.startOfDay(LocalDate.of(year, 1, 1));
    }

    private MembershipTier tierFor(BigDecimal qualifyingAmount) {
        if (qualifyingAmount.compareTo(DIAMOND_THRESHOLD) >= 0) {
            return MembershipTier.DIAMOND;
        }
        return qualifyingAmount.compareTo(GOLD_THRESHOLD) >= 0 ? MembershipTier.GOLD : MembershipTier.STAR;
    }
}
