package com.cinema.modules.auth.service.interfaces;

import com.cinema.modules.auth.enums.MembershipTier;

import java.util.List;
import java.util.Optional;

public interface IUserLoyaltyService {

    int addLoyaltyPoints(Long userId, int points);

    int redeemLoyaltyPoints(Long userId, int points);

    int findLoyaltyPoints(Long userId);

    Optional<MembershipTier> findMembershipTier(Long userId);

    boolean lockMember(Long userId);

    boolean updateMembershipTier(Long userId, MembershipTier membershipTier);

    List<Long> findUpgradedMemberIds();
}
