package com.cinema.modules.auth.service;

import com.cinema.modules.auth.dto.response.CustomerLookupResponse;
import com.cinema.modules.auth.dto.response.UserContactResponse;
import com.cinema.modules.auth.entity.User;
import com.cinema.modules.auth.enums.UserStatus;
import com.cinema.modules.auth.repository.UserRepository;
import com.cinema.modules.auth.repository.UserRepository.UserDisplayName;
import com.cinema.modules.auth.service.interfaces.IUserQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserQueryService implements IUserQueryService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    @Override
    public Optional<UserContactResponse> findContact(Long userId) {
        return userRepository.findById(userId)
                .map(user -> new UserContactResponse(user.getId(), user.getEmail(), user.getFullName()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, String> findDisplayNames(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findDisplayNamesByIdIn(userIds).stream()
                .collect(Collectors.toMap(UserDisplayName::getId, UserDisplayName::getFullName));
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<CustomerLookupResponse> findActiveCustomerByKeyword(String keyword) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (normalizedKeyword.isEmpty()) {
            return Optional.empty();
        }
        Optional<User> optionalUser = normalizedKeyword.contains("@")
                ? userRepository.findByEmail(normalizedKeyword.toLowerCase(Locale.ROOT))
                : userRepository.findByPhone(normalizedKeyword.replaceAll("[\\s.-]", ""));
        return optionalUser
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .map(user -> new CustomerLookupResponse(
                        user.getId(),
                        user.getFullName(),
                        user.getEmail(),
                        user.getPhone(),
                        user.getTier(),
                        user.getLoyaltyPoints()));
    }
}
