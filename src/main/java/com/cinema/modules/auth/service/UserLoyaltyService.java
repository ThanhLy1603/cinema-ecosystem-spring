package com.cinema.modules.auth.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.auth.entity.User;
import com.cinema.modules.auth.enums.MembershipTier;
import com.cinema.modules.auth.repository.UserRepository;
import com.cinema.modules.auth.service.interfaces.IUserLoyaltyService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class UserLoyaltyService implements IUserLoyaltyService {

    private final UserRepository userRepository;

    public UserLoyaltyService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    @Override
    public int addLoyaltyPoints(Long userId, int points) {
        if (userRepository.addLoyaltyPoints(userId, points) == 0) {
            throw new AppException("Không tìm thấy người dùng", HttpStatus.NOT_FOUND, "USER_NOT_FOUND");
        }
        return userRepository.findLoyaltyPointsById(userId).orElse(0);
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<MembershipTier> findMembershipTier(Long userId) {
        return userRepository.findById(userId).map(User::getTier);
    }

    @Transactional
    @Override
    public boolean lockMember(Long userId) {
        return userRepository.lockById(userId).isPresent();
    }

    @Transactional
    @Override
    public boolean updateMembershipTier(Long userId, MembershipTier membershipTier) {
        return userRepository.updateTier(userId, membershipTier) > 0;
    }

    @Transactional(readOnly = true)
    @Override
    public List<Long> findUpgradedMemberIds() {
        return userRepository.findIdsByTierNot(MembershipTier.STAR);
    }

    @Transactional
    @Override
    public int redeemLoyaltyPoints(Long userId, int points) {
        if (userRepository.redeemLoyaltyPoints(userId, points) == 0) {
            throw new AppException("Số điểm hiện có không đủ để đổi", HttpStatus.CONFLICT, "NOT_ENOUGH_POINTS");
        }
        return findLoyaltyPoints(userId);
    }

    @Transactional(readOnly = true)
    @Override
    public int findLoyaltyPoints(Long userId) {
        return userRepository.findLoyaltyPointsById(userId).orElse(0);
    }
}
