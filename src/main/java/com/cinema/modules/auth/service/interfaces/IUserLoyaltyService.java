package com.cinema.modules.auth.service.interfaces;

import com.cinema.modules.auth.enums.MembershipTier;

import java.util.Optional;

public interface IUserLoyaltyService {

    int addLoyaltyPoints(Long userId, int points);

    Optional<MembershipTier> findMembershipTier(Long userId);
}
