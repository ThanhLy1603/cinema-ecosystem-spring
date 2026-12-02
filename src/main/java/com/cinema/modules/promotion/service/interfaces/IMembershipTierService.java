package com.cinema.modules.promotion.service.interfaces;

import java.util.Set;

public interface IMembershipTierService {

    void refreshTier(Long userId);

    Set<Long> findMembersToReview();
}
